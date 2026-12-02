package com.strawberryespresso.controller;

import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Rating;

/**
 * Manages ratings in plain arrays (no Collections). Persists to ratings.txt:
 * errandId|runnerId|stars|comment
 */
public class RatingController {

    private static final String FILE = "data/ratings.txt";

    private Rating[] ratings;
    private int ratingCount;

    public RatingController() {
        ratings = new Rating[200];
        ratingCount = 0;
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
                ratings[ratingCount++] = new Rating(f[0], f[1],
                        Integer.parseInt(f[2].trim()), f[3]);
            } catch (NumberFormatException e) {
                // skip malformed line
            }
        }
    }

    private void save() {
        String[] lines = new String[ratingCount];
        for (int i = 0; i < ratingCount; i++) {
            Rating r = ratings[i];
            lines[i] = TextFileUtil.joinFields(new String[] {
                    r.getErrandId(), r.getRunnerId(),
                    String.valueOf(r.getStars()), r.getComment()});
        }
        TextFileUtil.writeLines(FILE, lines);
    }
}
