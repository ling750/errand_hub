package com.strawberryespresso.controller;

import com.strawberryespresso.cloud.CloudSync;
import com.strawberryespresso.fileio.TextFileUtil;

/**
 * Stores the runners' latest weekly reports as records (plain arrays, no
 * Collections) so the latest report survives restarts, syncs to the cloud
 * and merges back on startup - the same LWW pattern as the data controllers.
 *
 * ONE record per runner: generating a new report overwrites the old one,
 * so the store always holds a runner's most recent report only.
 *
 * Record line format (reports.txt):
 *   runnerId|weekStart|stamp|signature|report text with newlines escaped as "~"
 * The signature ("w=..;e=..;c=..;r=..") summarises the underlying data so
 * ReportService can detect "nothing changed" without re-running the AI.
 * Cloud key = runnerId. Legacy lines (4 fields, no signature, or a
 * "runnerId__weekStart" cloud key) are normalised on load/pull.
 */
public class ReportStoreController {

    private boolean pushSuppressed = false; // true during saveMerged

    private static final String FILE = "data/reports.txt";
    private static final String STORE = "reports";

    private String[] ids;        // runnerId (one record per runner)
    private String[] lines;      // full record line (runnerId|weekStart|stamp|signature|body)
    private long[] updated;
    private int count;

    public ReportStoreController() {
        ids = new String[100];
        lines = new String[100];
        updated = new long[100];
        load();
    }

    public int getReportCount() { return count; }

    /** Does this runner have a stored (latest) report at all? */
    public boolean hasLatest(String runnerId) {
        return findIndex(runnerId) >= 0;
    }

    /** The stored report's weekStart, or null when the runner has none. */
    public String latestWeek(String runnerId) {
        int idx = findIndex(runnerId);
        return idx < 0 ? null : field(lines[idx], 1);
    }

    /**
     * The runner's latest stored report as a flat array:
     * [0]=weekStart, [1]=signature, [2..]=report txt lines; null when absent.
     */
    public String[] loadLatestRecord(String runnerId) {
        int idx = findIndex(runnerId);
        if (idx < 0) return null;
        String line = lines[idx];
        String[] body = unescapeBody(line);
        String[] out = new String[2 + body.length];
        out[0] = field(line, 1);
        out[1] = field(line, 3);
        for (int i = 0; i < body.length; i++) out[2 + i] = body[i];
        return out;
    }

    /** ReportStore bridge: does this runner have a report for this week? */
    public boolean exists(String runnerId, String weekStart) {
        int idx = findIndex(runnerId);
        return idx >= 0 && weekStart.equals(field(lines[idx], 1));
    }

    /** The stored txt lines of one week's report, or null when absent. */
    public String[] loadReport(String runnerId, String weekStart) {
        int idx = findIndex(runnerId);
        if (idx < 0 || !weekStart.equals(field(lines[idx], 1))) return null;
        return unescapeBody(lines[idx]);
    }

    /**
     * Saves (insert-or-overwrite) the runner's ONE latest report and
     * persists (txt + cloud). The previous report - any week - is replaced.
     */
    public void saveReport(String runnerId, String weekStart, String signature,
                           String[] txtLines, long stamp) {
        String body = escapeBody(txtLines);
        String line = runnerId + "|" + weekStart + "|" + stamp + "|" + signature + "|" + body;
        int idx = findIndex(runnerId);
        if (idx >= 0) {
            lines[idx] = line;
            updated[idx] = stamp;
        } else {
            if (count >= ids.length) return; // 100-runner cap per dataset, MVP
            ids[count] = runnerId;
            lines[count] = line;
            updated[count] = stamp;
            count++;
        }
        persist();
        CloudSync.push(STORE, runnerId, line, stamp);
    }

    // ---- cloud merge support (mirrors the other controllers) ----

    /**
     * Cloud pull support: replace-or-append one merged report record.
     * Legacy cloud keys ("runnerId__weekStart") are normalised to the
     * runnerId; last-write-wins on the record stamp.
     */
    public void applyCloudRecord(String id, String line) {
        String runner = cloudRunnerId(id);
        String week = field(line, 1);
        if (runner.isEmpty() || week.isEmpty()) return;
        long stamp = parseStamp(line);
        int idx = findIndex(runner);
        if (idx >= 0) {
            if (updated[idx] >= stamp) return; // LWW: local copy is current
            lines[idx] = line;
            updated[idx] = stamp;
            return;
        }
        if (count >= ids.length) return;
        ids[count] = runner;
        lines[count] = line;
        updated[count] = stamp;
        count++;
    }

    /** "runnerId__weekStart" legacy keys collapse to the runnerId part. */
    private String cloudRunnerId(String id) {
        if (id == null) return "";
        int sep = id.indexOf("__");
        return sep > 0 ? id.substring(0, sep) : id;
    }

    /** Current record lines for the local merge input. */
    public String[] allLines() {
        String[] out = new String[count];
        for (int i = 0; i < count; i++) out[i] = lines[i];
        return out;
    }

    public String idAt(int i) { return i < count ? ids[i] : null; }
    public long updatedAt(int i) { return i < count ? updated[i] : 0; }

    /**
     * Cloud-sync support: rewrites the local txt AND pushes records the
     * cloud has never seen (bootstrap of a fresh database).
     */
    void syncAll() {
        persist();
        String[] allIds = new String[count];
        String[] allLines = new String[count];
        long[] stamps = new long[count];
        for (int i = 0; i < count; i++) {
            allIds[i] = ids[i];
            allLines[i] = lines[i];
            stamps[i] = updated[i];
        }
        CloudSync.pushAll(STORE, allIds, allLines, stamps);
    }

    /** Cloud-merge support: rewrite local txt WITHOUT pushing. */
    void saveMerged() {
        pushSuppressed = true;
        try {
            persist();
        } finally {
            pushSuppressed = false;
        }
    }

    // ---- internals ----

    /**
     * Loads reports.txt, normalising legacy formats: lines without a
     * signature field (4 fields) gain an empty one, and multiple records
     * for one runner (very old per-week storage) collapse to the newest
     * week. The next save/persist writes the clean one-record format.
     */
    private void load() {
        String[] fileLines = TextFileUtil.readLines(FILE);
        for (int i = 0; i < fileLines.length && count < ids.length; i++) {
            String line = fileLines[i].trim();
            if (line.isEmpty()) continue;
            String runner = field(line, 0);
            String week = field(line, 1);
            if (runner.isEmpty() || week.isEmpty()) continue;
            long stamp = parseStamp(line);
            int idx = findIndex(runner);
            if (idx >= 0) {
                // legacy duplicate: keep the newer week (newer stamp on ties)
                String keptWeek = field(lines[idx], 1);
                boolean newer = week.compareTo(keptWeek) > 0
                        || (week.equals(keptWeek) && stamp > updated[idx]);
                if (newer) {
                    lines[idx] = line;
                    updated[idx] = stamp;
                }
                continue;
            }
            ids[count] = runner;
            lines[count] = line;
            updated[count] = stamp;
            count++;
        }
    }

    /** Full-file save; NO cloud push when suppressed (merge rewrite). */
    private void persist() {
        String[] out = new String[count];
        for (int i = 0; i < count; i++) out[i] = lines[i];
        TextFileUtil.writeLines(FILE, out);
        if (!pushSuppressed) {
            String[] allIds = new String[count];
            String[] allLines = new String[count];
            long[] stamps = new long[count];
            for (int i = 0; i < count; i++) {
                allIds[i] = ids[i];
                allLines[i] = lines[i];
                stamps[i] = updated[i];
            }
            CloudSync.pushAll(STORE, allIds, allLines, stamps);
        }
    }

    private int findIndex(String runnerId) {
        for (int i = 0; i < count; i++) {
            if (ids[i].equals(runnerId)) return i;
        }
        return -1;
    }

    /** The n-th '|' field of a line (0-based); "" when out of range. */
    private String field(String line, int n) {
        if (line == null) return "";
        int start = 0;
        for (int k = 0; k < n; k++) {
            int p = line.indexOf('|', start);
            if (p < 0) return "";
            start = p + 1;
        }
        int end = line.indexOf('|', start);
        return end < 0 ? line.substring(start) : line.substring(start, end);
    }

    private long parseStamp(String line) {
        try {
            return Long.parseLong(field(line, 2).trim());
        } catch (NumberFormatException e) {
            return System.currentTimeMillis(); // unknown stamp: treat as fresh
        }
    }

    /** Signature shape: ";"-separated "k=v" pairs ("w=2026-12-06;e=12.50;..."). */
    private boolean looksLikeSignature(String s) {
        return s != null && s.contains(";") && s.contains("=")
                && s.indexOf('=') < s.indexOf(';');
    }

    /** Newlines become "~"; '|' inside text is already handled by joinFields. */
    private String escapeBody(String[] txtLines) {
        StringBuilder sb = new StringBuilder(512);
        for (int i = 0; i < txtLines.length; i++) {
            if (i > 0) sb.append('~');
            sb.append(txtLines[i].replace('|', '/'));
        }
        return sb.toString();
    }

    /**
     * Reverses escapeBody after the header fields, auto-detecting the
     * body's field index: 4 when field 3 looks like a signature
     * ("w=..;e=.." k=v pairs), otherwise 3 (legacy lines without one).
     */
    private String[] unescapeBody(String line) {
        int bodyFieldIndex = looksLikeSignature(field(line, 3)) ? 4 : 3;
        String body = "";
        int p = 0;
        for (int k = 0; k < bodyFieldIndex; k++) {
            int next = line.indexOf('|', p);
            if (next < 0) {
                return new String[0]; // fewer fields than expected
            }
            p = next + 1;
        }
        if (p > 0) body = line.substring(p);
        // count '~' segments, then split manually (String methods only)
        int segments = 1;
        for (int i = 0; i < body.length(); i++) {
            if (body.charAt(i) == '~') segments++;
        }
        String[] out = new String[segments];
        int seg = 0;
        int start = 0;
        for (int i = 0; i <= body.length(); i++) {
            if (i == body.length() || body.charAt(i) == '~') {
                out[seg++] = body.substring(start, i);
                start = i + 1;
            }
        }
        return out;
    }
}
