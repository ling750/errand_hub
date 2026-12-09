package com.strawberryespresso.controller;

import com.strawberryespresso.cloud.CloudSync;
import com.strawberryespresso.fileio.TextFileUtil;

/**
 * Manages runner-saved errands as runnerId|errandId pairs in plain arrays
 * (no Collections). Persists to saved.txt, one pair per line.
 * Every save also mirrors changed records to the cloud (CloudSync); the
 * cloud key is runnerId__errandId so pairs are individually addressable.
 */
public class SavedController {

    private boolean pushSuppressed = false; // true during saveMerged

    private static final String FILE = "data/saved.txt";
    private static final String STORE = "saved";

    private String[] runnerIds;
    private String[] errandIds;
    private int savedCount;
    private long[] updated;      // per-record updatedAt for cloud sync (LWW)
    private String[] lineCache;  // last-written txt line per record

    public SavedController() {
        runnerIds = new String[200];
        errandIds = new String[200];
        savedCount = 0;
        updated = new long[200];
        lineCache = new String[200];
        load();
    }

    public int getSavedCount() { return savedCount; }

    /** Saves an errand for a runner; no-op when already saved or full. */
    public void add(String runnerId, String errandId) {
        if (savedCount >= runnerIds.length) return;
        if (isSaved(runnerId, errandId)) return;
        runnerIds[savedCount] = runnerId;
        errandIds[savedCount] = errandId;
        savedCount++;
        save();
    }

    /** Removes a saved pair; no-op when not saved. */
    public void remove(String runnerId, String errandId) {
        for (int i = 0; i < savedCount; i++) {
            if (runnerIds[i].equals(runnerId) && errandIds[i].equals(errandId)) {
                // shift left to keep arrays dense
                for (int j = i; j < savedCount - 1; j++) {
                    runnerIds[j] = runnerIds[j + 1];
                    errandIds[j] = errandIds[j + 1];
                }
                runnerIds[savedCount - 1] = null;
                errandIds[savedCount - 1] = null;
                savedCount--;
                save();
                return;
            }
        }
    }

    public boolean isSaved(String runnerId, String errandId) {
        for (int i = 0; i < savedCount; i++) {
            if (runnerIds[i].equals(runnerId) && errandIds[i].equals(errandId)) return true;
        }
        return false;
    }

    /** Errand ids a runner saved, in save order. */
    public String[] errandIdsFor(String runnerId) {
        String[] temp = new String[savedCount];
        int n = 0;
        for (int i = 0; i < savedCount; i++) {
            if (runnerIds[i].equals(runnerId)) temp[n++] = errandIds[i];
        }
        String[] result = new String[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
    }

    private void load() {
        String[] lines = TextFileUtil.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] f = TextFileUtil.splitFields(line);
            if (f.length < 2) continue;
            runnerIds[savedCount] = f[0];
            errandIds[savedCount] = f[1];
            lineCache[savedCount] = line;
            savedCount++;
        }
    }

    void save() {
        String[] lines = new String[savedCount];
        String[] ids = new String[savedCount];
        long[] stamps = new long[savedCount];
        long now = System.currentTimeMillis();
        for (int i = 0; i < savedCount; i++) {
            lines[i] = TextFileUtil.joinFields(new String[] {runnerIds[i], errandIds[i]});
            if (lineCache[i] == null || !lineCache[i].equals(lines[i])) {
                updated[i] = now;
                lineCache[i] = lines[i];
            }
            ids[i] = runnerIds[i] + "__" + errandIds[i];
            stamps[i] = updated[i];
        }
        TextFileUtil.writeLines(FILE, lines);
        if (!pushSuppressed) CloudSync.pushAll(STORE, ids, lines, stamps);
    }

    /** Cloud pull support: replace-or-append one merged pair line. */
    public void applyCloudRecord(String id, String line) {
        String[] f = TextFileUtil.splitFields(line);
        if (f.length < 2) return;
        for (int i = 0; i < savedCount; i++) {
            if (runnerIds[i].equals(f[0]) && errandIds[i].equals(f[1])) {
                lineCache[i] = line;
                return;
            }
        }
        if (savedCount >= runnerIds.length) return;
        runnerIds[savedCount] = f[0];
        errandIds[savedCount] = f[1];
        lineCache[savedCount] = line;
        savedCount++;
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
