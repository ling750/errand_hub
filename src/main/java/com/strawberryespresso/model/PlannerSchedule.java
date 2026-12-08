package com.strawberryespresso.model;

/**
 * Structured plan produced by the Intelligent Errand Planner.
 * Per-errand arrays are parallel (same order as orderedErrandIds):
 * estimates/conflicts/travel legs/finish times sit at index i for
 * errand i; actionAssignment says which action (0-based stop) each
 * errand belongs to. instructions is the numbered step list the runner
 * follows — always present (deterministically generated when AI is
 * offline), never the source of truth for times (the backend arrays are).
 */
public class PlannerSchedule {

    private String[] orderedErrandIds;    // recommended execution order
    private double[] estimatedMinutes;    // per-errand travel + task (parallel)
    private String[] conflictFlags;       // per-errand warnings, null = none (parallel)
    private double[] travelLegMinutes;    // per-errand travel part only (parallel)
    private double[] finishMinutes;       // per-errand finish time, min since midnight (parallel)
    private int[] actionAssignment;       // per-errand action index 0..actionCount-1 (parallel)
    private String[] instructions;        // numbered step list (one per action)
    private int errandCount;
    private int conflictCount;
    private int actionCount;
    private String aiSummary;             // one-line AI reasoning
    private boolean aiUsed;               // false = deterministic deadline fallback
    private String origin;                // landmark the plan starts from
    private String originNote;            // detection note for the origin

    public PlannerSchedule(String[] orderedErrandIds, double[] estimatedMinutes,
                           String[] conflictFlags, double[] travelLegMinutes,
                           double[] finishMinutes, int[] actionAssignment,
                           String[] instructions, int errandCount, int conflictCount,
                           int actionCount, String aiSummary, boolean aiUsed,
                           String origin, String originNote) {
        this.orderedErrandIds = orderedErrandIds;
        this.estimatedMinutes = estimatedMinutes;
        this.conflictFlags = conflictFlags;
        this.travelLegMinutes = travelLegMinutes;
        this.finishMinutes = finishMinutes;
        this.actionAssignment = actionAssignment;
        this.instructions = instructions == null ? new String[0] : instructions;
        this.errandCount = errandCount;
        this.conflictCount = conflictCount;
        this.actionCount = actionCount;
        this.aiSummary = aiSummary;
        this.aiUsed = aiUsed;
        this.origin = origin == null ? "" : origin;
        this.originNote = originNote == null ? "" : originNote;
    }

    public String[] getOrderedErrandIds() { return orderedErrandIds; }
    public double[] getEstimatedMinutes() { return estimatedMinutes; }
    public String[] getConflictFlags() { return conflictFlags; }
    public double[] getTravelLegMinutes() { return travelLegMinutes; }
    public double[] getFinishMinutes() { return finishMinutes; }
    public int[] getActionAssignment() { return actionAssignment; }
    public String[] getInstructions() { return instructions; }
    public int getErrandCount() { return errandCount; }
    public int getConflictCount() { return conflictCount; }
    public int getActionCount() { return actionCount; }
    public String getAiSummary() { return aiSummary; }
    public boolean isAiUsed() { return aiUsed; }
    public String getOrigin() { return origin; }
    public String getOriginNote() { return originNote; }

    /**
     * One shared duration formatter (GUI + console): short-unit style,
     * e.g. "45 m", "1 h 30 m", "2 h".
     */
    public static String durationText(double minutes) {
        long total = Math.round(minutes);
        long h = total / 60;
        long m = total % 60;
        if (h == 0) {
            return m + " m";
        }
        return m == 0 ? h + " h" : h + " h " + m + " m";
    }

    /** Clock text for a minutes-since-midnight value: "15:10". */
    public static String clockText(double minutesSinceMidnight) {
        long total = Math.round(minutesSinceMidnight);
        long h = (total / 60) % 24;
        long m = total % 60;
        return String.format("%02d:%02d", h, m);
    }
}
