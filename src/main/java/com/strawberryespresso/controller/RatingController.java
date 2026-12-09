package com.strawberryespresso.controller;

import com.strawberryespresso.cloud.CloudSync;
import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Rating;

/**
 * Manages ratings in plain arrays (no Collections). Persists to ratings.txt:
 * errandId|runnerId|stars|comment
 * Every save also mirrors changed records to the cloud (CloudSync).
 */
public class RatingController {

    private boolean pushSuppressed = false; // true during saveMerged

    private static final String FILE = "data/ratings.txt";
    private static final String STORE = "ratings";

    private Rating[] ratings;
    private int ratingCount;
    private long[] updated;      // per-record updatedAt for cloud sync (LWW)
    private String[] lineCache;  // last-written txt line per record

    public RatingController() {
        ratings = new Rating[200];
        ratingCount = 0;
        updated = new long[200];
        lineCache = new String[200];
        load();
    }

    public int getRatingCount() { return ratingCount; }

    public void add(String errandId, String runnerId, int stars, String comment) {
        if (ratingCount >= ratings.length) return;
        ratings[ratingCount++] = new Rating(errandId, runnerId, stars, comment);
        save();
    }

    /** Ratings received by one runner. */
    public Rating[] findByRunner(String runnerId) {
        Rating[] temp = new Rating[ratingCount];
        int n = 0;
        for (int i = 0; i < ratingCount; i++) {
            if (ratings[i].getRunnerId().equals(runnerId)) temp[n++] = ratings[i];
        }
        Rating[] result = new Rating[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
    }

    /** Average stars for a runner; 0.0 when unrated (used by matching). */
    public double averageStarsFor(String runnerId) {
        int total = 0;
        int n = 0;
        for (int i = 0; i < ratingCount; i++) {
            if (ratings[i].getRunnerId().equals(runnerId)) {
                total += ratings[i].getStars();
                n++;
            }
        }
        if (n == 0) return 0.0;
        return (double) total / n;
    }

    /** Loop-based lookup by errand id; null if not rated yet. */
    public Rating findByErrand(String errandId) {
        for (int i = 0; i < ratingCount; i++) {
            if (ratings[i].getErrandId().equals(errandId)) return ratings[i];
        }
        return null;
    }

    // ---- persistence ----

    private void load() {
        String[] lines = TextFileUtil.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] f = TextFileUtil.splitFields(line);
            if (f.length < 4) continue;
            try {
                ratings[ratingCount] = new Rating(f[0], f[1],
                        Integer.parseInt(f[2].trim()), f[3]);
                lineCache[ratingCount] = line;
                ratingCount++;
            } catch (NumberFormatException e) {
                // skip malformed line
            }
        }
    }

    void save() {
        String[] lines = new String[ratingCount];
        String[] ids = new String[ratingCount];
        long[] stamps = new long[ratingCount];
        long now = System.currentTimeMillis();
        for (int i = 0; i < ratingCount; i++) {
            Rating r = ratings[i];
            lines[i] = TextFileUtil.joinFields(new String[] {
                    r.getErrandId(), r.getRunnerId(),
                    String.valueOf(r.getStars()), r.getComment()});
            if (lineCache[i] == null || !lineCache[i].equals(lines[i])) {
                updated[i] = now;
                lineCache[i] = lines[i];
            }
            ids[i] = r.getErrandId();
            stamps[i] = updated[i];
        }
        TextFileUtil.writeLines(FILE, lines);
        if (!pushSuppressed) CloudSync.pushAll(STORE, ids, lines, stamps);
    }

    /** Cloud pull support: replace-or-append one merged rating line. */
    public void applyCloudRecord(String id, String line) {
        String[] f = TextFileUtil.splitFields(line);
        if (f.length < 4) return;
        try {
            Rating r = new Rating(id, f[1], Integer.parseInt(f[2].trim()), f[3]);
            for (int i = 0; i < ratingCount; i++) {
                if (ratings[i].getErrandId().equals(id)) {
                    ratings[i] = r;
                    lineCache[i] = line;
                    return;
                }
            }
            if (ratingCount >= ratings.length) return;
            ratings[ratingCount] = r;
            lineCache[ratingCount] = line;
            ratingCount++;
        } catch (NumberFormatException e) {
            // skip malformed record
        }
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
