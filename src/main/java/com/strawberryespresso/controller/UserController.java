package com.strawberryespresso.controller;

import com.strawberryespresso.cloud.CloudSync;
import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Requester;
import com.strawberryespresso.model.Runner;
import com.strawberryespresso.model.User;

/**
 * Manages users in plain arrays (no Collections). Persists to users.txt:
 * userId|name|password|userType|activeRole|available|baseLocation|photoPath
 * userType: RQ (Requester) or RN (Runner) - the object type;
 * activeRole: which dashboard is active (role switching);
 * available: 1/0, only meaningful for runners;
 * photoPath: local file URI of the profile picture (avatars/ dir).
 * Every save also mirrors changed records to the cloud (CloudSync), which
 * carries the avatar image as base64 so profiles cross machines intact.
 */
public class UserController {

    private boolean pushSuppressed = false; // true during saveMerged

    private static final String FILE = "data/users.txt";
    private static final String STORE = "users";

    private User[] users;
    private int userCount;
    private long[] updated;      // per-record updatedAt for cloud sync (LWW)
    private String[] lineCache;  // last-written txt line per record; null = new
    private String[] avatarB64;  // per-record avatar base64 for cloud push

    public UserController() {
        users = new User[100];
        userCount = 0;
        updated = new long[100];
        lineCache = new String[100];
        avatarB64 = new String[100];
        load();
    }

    public int getUserCount() { return userCount; }

    /** Registers a new user with the given primary type. Persists immediately. */
    public boolean register(String userId, String name, String password, boolean asRunner) {
        if (userCount >= users.length) return false;
        if (findById(userId) != null) return false; // duplicate id
        User u = asRunner
                ? new Runner(userId, name, password, User.ROLE_RUNNER)
                : new Requester(userId, name, password, User.ROLE_REQUESTER);
        users[userCount++] = u;
        save();
        return true;
    }

    /**
     * Switches the user's dashboard role. The object is re-created as the
     * opposite subclass via createSwappedRole() (polymorphism), keeping the
     * same identity. Persists immediately.
     */
    public boolean switchRole(String userId) {
        User u = findById(userId);
        if (u == null) return false;
        User swapped = u.createSwappedRole();
        for (int i = 0; i < userCount; i++) {
            if (users[i] == u) {
                users[i] = swapped;
                break;
            }
        }
        save();
        return true;
    }

    public boolean updateProfile(String userId, String newName, String newPhotoPath) {
        User u = findById(userId);
        if (u == null) return false;
        u.setName(newName);
        u.setPhotoPath(newPhotoPath);
        save();
        return true;
    }

    /** Loop-based search by id; returns null if not found. */
    public User findById(String userId) {
        for (int i = 0; i < userCount; i++) {
            if (users[i].getUserId().equals(userId)) return users[i];
        }
        return null;
    }

    /** Login check; returns the user or null on bad credentials. */
    public User login(String userId, String password) {
        User u = findById(userId);
        if (u != null && u.checkPassword(password)) return u;
        return null;
    }

    public User[] getAll() {
        User[] copy = new User[userCount];
        for (int i = 0; i < userCount; i++) copy[i] = users[i];
        return copy;
    }

    // ---- persistence ----

    private void load() {
        String[] lines = TextFileUtil.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] f = TextFileUtil.splitFields(line);
            if (f.length < 6) continue;
            User u;
            if ("RN".equals(f[3])) {
                Runner r = new Runner(f[0], f[1], f[2], f[4]);
                r.setAvailable("1".equals(f[5]));
                u = r;
            } else {
                u = new Requester(f[0], f[1], f[2], f[4]);
            }
            if (f.length >= 7) u.setBaseLocation(f[6]);
            if (f.length >= 8) u.setPhotoPath(f[7]);
            users[userCount] = u;
            lineCache[userCount] = line; // unchanged since last disk write
            avatarB64[userCount] = CloudSync.readAvatar(u.getPhotoPath());
            userCount++;
        }
    }

    void save() {
        String[] lines = new String[userCount];
        String[] cloudLines = new String[userCount];
        String[] ids = new String[userCount];
        long[] stamps = new long[userCount];
        long now = System.currentTimeMillis();
        for (int i = 0; i < userCount; i++) {
            User u = users[i];
            String type = (u instanceof Runner) ? "RN" : "RQ";
            String available = (u instanceof Runner) ? (((Runner) u).isAvailable() ? "1" : "0") : "";
            lines[i] = TextFileUtil.joinFields(new String[] {
                    u.getUserId(), u.getName(), u.getPasswordForFile(), type,
                    u.getActiveRole(), available, u.getBaseLocation(), u.getPhotoPath()});
            // cloud record drops the retired fields (available, baseLocation):
            // userId|name|password|userType|activeRole|photoPath
            cloudLines[i] = TextFileUtil.joinFields(new String[] {
                    u.getUserId(), u.getName(), u.getPasswordForFile(), type,
                    u.getActiveRole(), u.getPhotoPath()});
            if (lineCache[i] == null || !lineCache[i].equals(lines[i])) {
                updated[i] = now;
                lineCache[i] = lines[i];
            }
            // keep the avatar payload fresh for the push
            String b64 = CloudSync.readAvatar(u.getPhotoPath());
            if (b64 != null) avatarB64[i] = b64;
            ids[i] = u.getUserId();
            stamps[i] = updated[i];
        }
        TextFileUtil.writeLines(FILE, lines);
        if (!pushSuppressed) pushUsers(ids, cloudLines, stamps);
    }

    /** Pushes user records; users carry their avatar base64 alongside. */
    private void pushUsers(String[] ids, String[] lines, long[] stamps) {
        if (!CloudSync.isConfigured()) return;
        for (int i = 0; i < ids.length; i++) {
            if (stamps[i] <= 0 && CloudSync.stampOf(STORE, ids[i]) > 0) {
                continue; // unchanged and already known to the cloud
            }
            long stamp = stamps[i] > 0 ? stamps[i] : System.currentTimeMillis();
            CloudSync.pushUser(STORE, ids[i], lines[i], stamp, avatarB64[i]);
            if (stamps[i] <= 0) CloudSync.setStamp(STORE, ids[i], stamp);
        }
    }

    /**
     * Cloud pull support: applies one merged user record line (cloud
     * format: userId|name|password|userType|activeRole|photoPath - no
     * available/baseLocation, those are retired locally too, so only the
     * object type and activeRole are read). avatarBase64 (may be null) is
     * written to the local avatars/ dir and photoPath is remapped so the
     * picture resolves on this machine.
     */
    public void applyCloudRecord(String id, String line, String avatarBase64) {
        String[] f = TextFileUtil.splitFields(line);
        if (f.length < 6) return;
        User u = findById(id);
        if (u == null) {
            if (userCount >= users.length) return;
            if ("RN".equals(f[3])) {
                u = new Runner(f[0], f[1], f[2], f[4]);
            } else {
                u = new Requester(f[0], f[1], f[2], f[4]);
            }
            users[userCount] = u;
            lineCache[userCount] = null; // local line differs from cloud line
            avatarB64[userCount] = avatarBase64;
            updated[userCount] = 0; // came from the cloud; do not bounce back
            userCount++;
        } else {
            u.setName(f[1]);
            u.setPasswordForFile(f[2]);
            u.setActiveRole(f[4]);
            u = ensureType(u, f[3]);
            for (int i = 0; i < userCount; i++) {
                if (users[i] == u) {
                    lineCache[i] = null;
                    avatarB64[i] = avatarBase64;
                    updated[i] = 0;
                }
            }
        }
        // avatar: write the pulled image locally and point photoPath at it
        if (avatarBase64 != null) {
            String localPath = CloudSync.writeAvatar(avatarBase64);
            if (localPath != null) u.setPhotoPath(localPath);
        } else if (f.length >= 6) {
            u.setPhotoPath(f[5]);
        }
    }

    /** Re-creates the user as the subclass the record declares (RQ/RN). */
    private User ensureType(User u, String type) {
        boolean wantRunner = "RN".equals(type);
        boolean isRunner = (u instanceof Runner);
        if (wantRunner == isRunner) return u;
        return u.createSwappedRole();
    }

    /**
     * Cloud-sync support: rewrites the local txt AND pushes records the
     * cloud has never seen (bootstrap of a fresh database). Changed
     * records push normally; unchanged ones only bootstrap once.
     */
    void syncAll() {
        save();
    }

    /**
     * Cloud-merge support: rewrites the local txt after a startup cloud
     * merge WITHOUT pushing (records came from the cloud; their stamps
     * stay unchanged so they are not bounced back).
     */
    void saveMerged() {
        pushSuppressed = true;
        try {
            save();
        } finally {
            pushSuppressed = false;
        }
    }
}
