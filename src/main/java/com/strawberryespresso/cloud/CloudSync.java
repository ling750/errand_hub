package com.strawberryespresso.cloud;

import com.strawberryespresso.ai.JsonUtil;
import com.strawberryespresso.fileio.TextFileUtil;

import java.io.BufferedReader;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;

/**
 * Cross-machine cloud sync over the Firebase Realtime Database REST API.
 * The local data/*.txt files remain the source of truth (course rule);
 * this class mirrors each record to the cloud on every save and merges
 * newer cloud records back on startup (last-write-wins by updatedAt).
 *
 * Records are stored as per-record nodes keyed by id:
 *   /sync/users/{userId}        -> fields|updatedAt
 *   /sync/errands/{errandId}    -> fields|updatedAt
 *   ...same shape for ratings, payments, messages, saved (key = r|e).
 * "fields" is the exact txt line for that record, so serialization stays
 * in one place (the controllers) and the cloud is format-agnostic.
 * Avatars ride along as base64 on the user record and are written to the
 * local avatars/ dir on pull, with photoPath remapped to the local copy.
 *
 * Any network/config problem is silent: the app just runs local-only,
 * the same way AI features fall back when the AI service is offline.
 * No java.util Collections: records travel as parallel String arrays.
 */
public final class CloudSync {

    private static final String STATE_FILE = "data/sync_state.txt";
    private static final String AVATAR_DIR = "data/avatars";
    // stores synced across machines; saved/bookmarks is a retired feature
    private static final String[] STORES = {
            "users", "errands", "ratings", "payments", "messages"};

    // persistent per-record stamps: store -> (key|stamp) lines, plain arrays
    private static String[] stampKeys = new String[1000];
    private static long[] stampValues = new long[1000];
    private static int stampCount = 0;
    private static boolean stampsDirty = false;

    private static String dbUrl = null;   // null = cloud sync disabled (offline)
    private static String authSecret = null;
    private static boolean lastReachable = false;

    private CloudSync() {
        // static utility, never instantiated
    }

    /** Reads FIREBASE_DB_URL / FIREBASE_AUTH_SECRET from config.txt. */
    public static void configure() {
        dbUrl = null;
        authSecret = null;
        loadStamps();
        String[] lines = TextFileUtil.readLines("config.txt");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).trim();
            String value = line.substring(eq + 1).trim();
            if ("FIREBASE_DB_URL".equals(key) && !value.isEmpty()) dbUrl = value;
            if ("FIREBASE_AUTH_SECRET".equals(key) && !value.isEmpty()) authSecret = value;
        }
        if (dbUrl != null && dbUrl.endsWith("/")) {
            dbUrl = dbUrl.substring(0, dbUrl.length() - 1);
        }
    }

    /** True when a database URL is configured (network errors still fall back silently). */
    public static boolean isConfigured() {
        return dbUrl != null;
    }

    /** True when the last push/pull actually reached the database. */
    public static boolean isReachable() {
        return lastReachable;
    }

    /** Human-readable status for the startup line and login screen. */
    public static String statusText() {
        if (!isConfigured()) return "Cloud sync off (local only)";
        return lastReachable ? "Cloud sync online" : "Cloud sync offline (local only)";
    }

    // ---- push: one record up (called after each controller save) ----

    /**
     * Pushes one record. fields = the txt line for that record
     * (already '|' joined); id = the record key within the store.
     * Timestamps come from the caller so the value is the moment the
     * change happened, not the moment the push ran.
     */
    public static void push(String store, String id, String fields, long updatedAt) {
        if (!isConfigured()) return;
        String json = "{\"f\":\"" + JsonUtil.escape(fields) + "\","
                + "\"t\":" + updatedAt + "}";
        request("PUT", "/" + store + "/" + urlEncode(id) + ".json", json);
    }

    /** User records carry their avatar image as optional base64. */
    public static void pushUser(String store, String id, String fields,
                                long updatedAt, String avatarBase64) {
        if (!isConfigured()) return;
        String json = "{\"f\":\"" + JsonUtil.escape(fields) + "\","
                + "\"t\":" + updatedAt
                + (avatarBase64 != null ? ",\"a\":\"" + JsonUtil.escape(avatarBase64) + "\"" : "")
                + "}";
        request("PUT", "/" + store + "/" + urlEncode(id) + ".json", json);
        setStamp(store, id, updatedAt);
    }

    /**
     * Removes one record from the cloud (REST DELETE) and clears its
     * stamp. Used when a record is deleted locally (e.g. a chat thread
     * after its errand completes) so other machines remove it too.
     */
    public static void delete(String store, String id) {
        if (!isConfigured()) return;
        request("DELETE", "/" + store + "/" + urlEncode(id) + ".json", null);
        setStamp(store, id, -1); // -1 = deleted: pull must not resurrect it
    }

    /**
     * Pushes several records of one store in one go (the controllers save
     * the whole store after each change). Rules per record:
     *  - changed record (stamp > 0): push and remember its stamp;
     *  - unchanged record (stamp == 0): push once only if the cloud has no
     *    stamp for it yet - this bootstraps a fresh cloud database with the
     *    machine's full local store on the very first save;
     *  - record the pull just merged (remembered stamp newer than the
     *    in-memory stamp): skipped, it did not change locally.
     */
    public static void pushAll(String store, String[] ids, String[] fields, long[] updated) {
        if (!isConfigured()) return;
        long now = System.currentTimeMillis();
        for (int i = 0; i < ids.length && i < fields.length && i < updated.length; i++) {
            if (updated[i] > 0) {
                push(store, ids[i], fields[i], updated[i]);
                setStamp(store, ids[i], updated[i]);
            } else if (stampOf(store, ids[i]) <= 0) {
                // cloud has never seen this record: bootstrap it
                push(store, ids[i], fields[i], now);
                setStamp(store, ids[i], now);
            }
        }
    }

    // ---- pull: merge cloud -> local on startup ----

    /**
     * Result of a pull: parallel arrays (ids + field lines + timestamps +
     * raw record JSON), one entry per cloud record of one store. No Collections.
     */
    public static class Records {
        public final String[] ids;
        public final String[] fields;
        public final long[] updated;
        public final String[] raw; // raw record JSON (for extra keys like avatar)
        public Records(String[] ids, String[] fields, long[] updated, String[] raw) {
            this.ids = ids;
            this.fields = fields;
            this.updated = updated;
            this.raw = raw;
        }
    }

    /**
     * Downloads every record of one store. Returns null when offline or
     * the store is empty/missing remotely, so callers treat it as "no
     * cloud data" rather than an error.
     */
    public static Records pull(String store) {
        if (!isConfigured()) return null;
        String body = request("GET", "/" + store + ".json", null);
        if (body == null || body.equals("null") || body.isEmpty()) return null;

        String[] parts = JsonUtil.splitObject(body);
        String[] ids = new String[parts.length];
        String[] fields = new String[parts.length];
        long[] updated = new long[parts.length];
        String[] raw = new String[parts.length];
        int n = 0;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            // each part looks like "E001":{"f":"...","t":123,"a":"base64"}
            String id = unquote(part.substring(0, Math.max(0, part.indexOf(':'))));
            if (id.isEmpty()) continue;
            String f = JsonUtil.extractString(part, "f");
            if (f == null) continue;
            ids[n] = id;
            fields[n] = f;
            updated[n] = JsonUtil.extractLong(part, "t");
            raw[n] = part;
            n++;
        }
        if (n == 0) return null;
        return new Records(trim(ids, n), trim(fields, n), trimLong(updated, n), trim(raw, n));
    }

    /** Avatar base64 carried by one raw user record part; null if absent. */
    public static String avatarOf(String recordJson) {
        return JsonUtil.extractString(recordJson, "a");
    }

    /**
     * Merges one pulled store into a local one under last-write-wins.
     * localIds/localFields/localUpdated describe the current local rows;
     * returns the merged rows (dense, local order first, then newer cloud
     * additions). A cloud record wins when it carries a strictly newer
     * timestamp than the matching local row (or the local row is missing).
     */
    public static class MergeResult {
        public final String[] fields;
        public final long[] updated;
        public final boolean changed; // true when at least one row differs
        public MergeResult(String[] fields, long[] updated, boolean changed) {
            this.fields = fields;
            this.updated = updated;
            this.changed = changed;
        }
    }

    public static MergeResult merge(Records cloud, String[] localIds,
                                    String[] localFields, long[] localUpdated) {
        if (cloud == null) {
            return new MergeResult(localFields, localUpdated, false);
        }
        // start from local rows (nulls tolerated: a first pull onto an
        // empty store passes zero-length arrays)
        int n = localFields.length;
        String[] ids = new String[n + cloud.ids.length];
        String[] fields = new String[n + cloud.ids.length];
        long[] updated = new long[n + cloud.ids.length];
        for (int i = 0; i < n; i++) {
            ids[i] = localIds[i];
            fields[i] = localFields[i];
            updated[i] = localUpdated[i];
        }
        boolean changed = false;
        for (int c = 0; c < cloud.ids.length; c++) {
            int local = -1;
            for (int i = 0; i < n; i++) {
                if (cloud.ids[c].equals(ids[i])) { local = i; break; }
            }
            if (local < 0) {
                ids[n] = cloud.ids[c];
                fields[n] = cloud.fields[c];
                updated[n] = cloud.updated[c];
                n++;
                changed = true;
            } else if (cloud.updated[c] > updated[local]) {
                fields[local] = cloud.fields[c];
                updated[local] = cloud.updated[c];
                changed = true;
            }
        }
        return new MergeResult(trim(fields, n), trimLong(updated, n), changed);
    }

    // ---- per-record stamps (data/sync_state.txt): survives restarts ----

    /**
     * Last-known update stamp of one record, across runs. Lines look like
     * users|huiling|1796786437878. This is what makes last-write-wins
     * work: on startup the local stamp is compared against the cloud's.
     * A stamp of -1 means the record was deleted locally and must not be
     * resurrected by the next pull.
     */
    public static long stampOf(String store, String id) {
        String key = store + "|" + id;
        for (int i = 0; i < stampCount; i++) {
            if (stampKeys[i].equals(key)) return stampValues[i];
        }
        return 0;
    }

    /** Records/updates one record's stamp and persists the state file. */
    public static void setStamp(String store, String id, long stamp) {
        String key = store + "|" + id;
        for (int i = 0; i < stampCount; i++) {
            if (stampKeys[i].equals(key)) {
                stampValues[i] = stamp;
                stampsDirty = true;
                writeStamps();
                return;
            }
        }
        if (stampCount >= stampKeys.length) return; // 1000-record cap, MVP
        stampKeys[stampCount] = key;
        stampValues[stampCount] = stamp;
        stampCount++;
        stampsDirty = true;
        writeStamps();
    }

    private static void loadStamps() {
        stampCount = 0;
        String[] lines = TextFileUtil.readLines(STATE_FILE);
        for (int i = 0; i < lines.length && stampCount < stampKeys.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            int first = line.indexOf('|');
            int second = line.indexOf('|', first + 1);
            if (first < 0 || second < 0) continue;
            try {
                stampKeys[stampCount] = line.substring(0, second);
                stampValues[stampCount] = Long.parseLong(line.substring(second + 1).trim());
                stampCount++;
            } catch (NumberFormatException e) {
                // skip malformed line
            }
        }
    }

    private static void writeStamps() {
        if (!stampsDirty) return;
        String[] lines = new String[stampCount];
        for (int i = 0; i < stampCount; i++) {
            lines[i] = stampKeys[i] + "|" + stampValues[i];
        }
        TextFileUtil.writeLines(STATE_FILE, lines);
        stampsDirty = false;
    }

    // ---- avatars: base64 ride-along so profile pictures cross machines ----

    /** Reads the local avatar file and returns base64 text, or null. */
    public static String readAvatar(String photoPath) {
        Path p = avatarFile(photoPath);
        if (p == null || !Files.exists(p)) return null;
        try {
            return Base64.getEncoder().encodeToString(Files.readAllBytes(p));
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Writes a pulled avatar to the local avatars/ dir (timestamped name)
     * and returns a resolvable local path for users.txt/photoPath, or
     * null when the data is absent or unwritable.
     */
    public static String writeAvatar(String base64) {
        if (base64 == null || base64.isEmpty()) return null;
        try {
            Path dir = Paths.get(TextFileUtil.resolve(AVATAR_DIR));
            Files.createDirectories(dir);
            Path file = dir.resolve("avatar_" + System.currentTimeMillis() + ".png");
            Files.write(file, Base64.getDecoder().decode(base64));
            return file.toUri().toString();
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    /** Local filesystem path for a stored photoPath URI; null if not a local file. */
    private static Path avatarFile(String photoPath) {
        if (photoPath == null || !photoPath.startsWith("file:")) return null;
        try {
            return Paths.get(java.net.URI.create(photoPath));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ---- HTTP core (mirrors AIHelper's HttpURLConnection pattern) ----

    /**
     * Single REST call. Returns the response body or null on ANY failure
     * (offline, HTTP error, bad URL) - callers treat null as "stay local".
     */
    private static String request(String method, String path, String body) {
        HttpURLConnection conn = null;
        try {
            String url = dbUrl + path;
            if (authSecret != null) {
                url += (url.contains("?") ? "&" : "?") + "auth=" + urlEncode(authSecret);
            }
            conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
            conn.setRequestMethod(method);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            if (body != null) {
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = conn.getResponseCode();
            if (code != 200) { lastReachable = false; return null; }
            lastReachable = true;
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } catch (IOException | RuntimeException e) {
            lastReachable = false;
            return null; // offline mode: silently keep local-only data
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Firebase keys must be URL-safe (user ids are, saved keys contain '__'). */
    private static String urlEncode(String s) {
        String safe = "";
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.') {
                safe += c;
            } else {
                safe += "%" + Integer.toHexString(c).toUpperCase();
            }
        }
        return safe;
    }

    private static String unquote(String keyWithQuotes) {
        String k = keyWithQuotes.trim();
        if (k.startsWith("\"")) k = k.substring(1);
        if (k.endsWith("\"")) k = k.substring(0, k.length() - 1);
        return k;
    }

    private static String[] trim(String[] src, int n) {
        String[] out = new String[n];
        for (int i = 0; i < n; i++) out[i] = src[i];
        return out;
    }

    private static long[] trimLong(long[] src, int n) {
        long[] out = new long[n];
        for (int i = 0; i < n; i++) out[i] = src[i];
        return out;
    }
}
