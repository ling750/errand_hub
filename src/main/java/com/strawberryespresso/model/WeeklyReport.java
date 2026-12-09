package com.strawberryespresso.model;

/**
 * One generated weekly performance report for a runner (plain fields +
 * parallel String arrays, no Collections). Everything numeric here was
 * computed by the backend from errands/payments/ratings - the AI only
 * authored narrative and tips, never the numbers.
 */
public class WeeklyReport {

    private final String runnerId;
    private final String runnerName;
    private final String weekStart;   // yyyy-MM-dd of the report week's Sunday
    private final String weekEnd;     // yyyy-MM-dd of that week's Saturday
    private final boolean refreshed;  // true = same week regenerated, false = new week
    private final boolean unchanged;  // true = data signature matched; stored report re-served, AI skipped

    // scorecard
    private final double earnings;        // RM earned (paid payments) this week
    private final double pendingAmount;   // RM completed but not yet paid
    private final int completedCount;     // errands completed this week
    private final double avgRating;       // average stars over this week's ratings (0 = none)
    private final int ratingCount;
    private final int undatedCount;       // legacy completed rows without a date (excluded)

    // earnings-by-category parallel arrays
    private final String[] categories;
    private final double[] categoryAmounts;
    private final int[] categoryCounts;

    // activity log (errands completed in the week)
    private final String[] activityIds;
    private final String[] activityCategories;
    private final String[] activityRoutes;    // "pickup -> dropoff"
    private final String[] activityAmounts;   // preformatted "RM x.xx"
    private final String[] activityCompleted; // completion timestamps
    private final int activityCount;

    // ratings received this week
    private final String[] ratingStars;   // preformatted "4/5"
    private final String[] ratingComments;
    private final int ratingCount2;       // kept separate from avgRating inputs

    // week-over-week deltas (Double.NaN when there is no previous week)
    private final double prevEarnings;
    private final int prevCompleted;
    private final double prevAvgRating;

    // AI-authored text (deterministic fallback when AI is offline)
    private final String narrative;
    private final String[] tips;
    private final boolean aiUsed;
    private final long generatedAt;   // epoch millis (cloud stamp)

    public WeeklyReport(String runnerId, String runnerName, String weekStart, String weekEnd,
                        boolean refreshed, boolean unchanged, double earnings, double pendingAmount,
                        int completedCount, double avgRating, int ratingCount, int undatedCount,
                        String[] categories, double[] categoryAmounts, int[] categoryCounts,
                        String[] activityIds, String[] activityCategories, String[] activityRoutes,
                        String[] activityAmounts, String[] activityCompleted, int activityCount,
                        String[] ratingStars, String[] ratingComments, int ratingCount2,
                        double prevEarnings, int prevCompleted, double prevAvgRating,
                        String narrative, String[] tips, boolean aiUsed, long generatedAt) {
        this.runnerId = runnerId;
        this.runnerName = runnerName;
        this.weekStart = weekStart;
        this.weekEnd = weekEnd;
        this.refreshed = refreshed;
        this.unchanged = unchanged;
        this.earnings = earnings;
        this.pendingAmount = pendingAmount;
        this.completedCount = completedCount;
        this.avgRating = avgRating;
        this.ratingCount = ratingCount;
        this.undatedCount = undatedCount;
        this.categories = categories;
        this.categoryAmounts = categoryAmounts;
        this.categoryCounts = categoryCounts;
        this.activityIds = activityIds;
        this.activityCategories = activityCategories;
        this.activityRoutes = activityRoutes;
        this.activityAmounts = activityAmounts;
        this.activityCompleted = activityCompleted;
        this.activityCount = activityCount;
        this.ratingStars = ratingStars;
        this.ratingComments = ratingComments;
        this.ratingCount2 = ratingCount2;
        this.prevEarnings = prevEarnings;
        this.prevCompleted = prevCompleted;
        this.prevAvgRating = prevAvgRating;
        this.narrative = narrative;
        this.tips = tips;
        this.aiUsed = aiUsed;
        this.generatedAt = generatedAt;
    }

    public String getRunnerId() { return runnerId; }
    public String getRunnerName() { return runnerName; }
    public String getWeekStart() { return weekStart; }
    public String getWeekEnd() { return weekEnd; }
    /** True when this generation refreshed an existing report of the same week. */
    public boolean isRefreshed() { return refreshed; }
    /** True when nothing changed since the stored report (AI was skipped). */
    public boolean isUnchanged() { return unchanged; }
    public double getEarnings() { return earnings; }
    public double getPendingAmount() { return pendingAmount; }
    public int getCompletedCount() { return completedCount; }
    public double getAvgRating() { return avgRating; }
    public int getRatingCount() { return ratingCount; }
    public int getUndatedCount() { return undatedCount; }
    public String[] getCategories() { return categories; }
    public double[] getCategoryAmounts() { return categoryAmounts; }
    public int[] getCategoryCounts() { return categoryCounts; }
    public int getCategoryCount() { return categories == null ? 0 : categories.length; }
    public String[] getActivityIds() { return activityIds; }
    public String[] getActivityCategories() { return activityCategories; }
    public String[] getActivityRoutes() { return activityRoutes; }
    public String[] getActivityAmounts() { return activityAmounts; }
    public String[] getActivityCompleted() { return activityCompleted; }
    public int getActivityCount() { return activityCount; }
    public String[] getRatingStars() { return ratingStars; }
    public String[] getRatingComments() { return ratingComments; }
    public int getRatingEntries() { return ratingCount2; }
    public double getPrevEarnings() { return prevEarnings; }
    public int getPrevCompleted() { return prevCompleted; }
    public double getPrevAvgRating() { return prevAvgRating; }
    public String getNarrative() { return narrative; }
    public String[] getTips() { return tips; }
    public boolean isAiUsed() { return aiUsed; }
    public long getGeneratedAt() { return generatedAt; }

    /** "RM 12.50" style formatting used across the report surfaces. */
    public static String money(double amount) {
        return String.format("RM %.2f", amount);
    }
}
