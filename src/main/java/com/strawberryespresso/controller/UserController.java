package com.strawberryespresso.controller;

import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Requester;
import com.strawberryespresso.model.Runner;
import com.strawberryespresso.model.User;

/**
 * Manages users in plain arrays (no Collections). Persists to users.txt:
 * userId|name|password|userType|activeRole|available|baseLocation
 * userType: RQ (Requester) or RN (Runner) - the object type;
 * activeRole: which dashboard is active (role switching);
 * available: 1/0, only meaningful for runners;
 * baseLocation: campus landmark used for matching proximity.
 */
public class UserController {

    private static final String FILE = "data/users.txt";

    private User[] users;
    private int userCount;

    public UserController() {
        users = new User[100];
        userCount = 0;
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

    /** All runners, as a plain array (for matching). */
    public Runner[] getAllRunners() {
        Runner[] temp = new Runner[userCount];
        int n = 0;
        for (int i = 0; i < userCount; i++) {
            if (users[i] instanceof Runner) temp[n++] = (Runner) users[i];
        }
        Runner[] result = new Runner[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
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
            users[userCount++] = u;
        }
    }

    void save() {
        String[] lines = new String[userCount];
        for (int i = 0; i < userCount; i++) {
            User u = users[i];
            String type = (u instanceof Runner) ? "RN" : "RQ";
            String available = (u instanceof Runner) ? (((Runner) u).isAvailable() ? "1" : "0") : "";
            lines[i] = TextFileUtil.joinFields(new String[] {
                    u.getUserId(), u.getName(), u.getPasswordForFile(), type,
                    u.getActiveRole(), available, u.getBaseLocation(), u.getPhotoPath()});
        }
        TextFileUtil.writeLines(FILE, lines);
    }
}
