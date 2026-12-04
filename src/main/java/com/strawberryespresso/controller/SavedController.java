package com.strawberryespresso.controller;

import com.strawberryespresso.fileio.TextFileUtil;

/**
 * Manages runner-saved errands as runnerId|errandId pairs in plain arrays
 * (no Collections). Persists to saved.txt, one pair per line.
 */
public class SavedController {

    private static final String FILE = "data/saved.txt";

    private String[] runnerIds;
    private String[] errandIds;
    private int savedCount;

    public SavedController() {
        runnerIds = new String[200];
        errandIds = new String[200];
        savedCount = 0;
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
            savedCount++;
        }
    }

    private void save() {
        String[] lines = new String[savedCount];
        for (int i = 0; i < savedCount; i++) {
            lines[i] = TextFileUtil.joinFields(new String[] {runnerIds[i], errandIds[i]});
        }
        TextFileUtil.writeLines(FILE, lines);
    }
}
