package com.strawberryespresso.model;

/** Structured plan produced by the Intelligent Errand Planner. */
public class PlannerSchedule {

    private String[] orderedErrandIds;   // recommended execution order
    private double[] estimatedHours;     // per-errand estimates (parallel arrays)
    private String[] conflictFlags;      // human-readable conflict warnings
    private int errandCount;
    private int conflictCount;
    private String aiSummary;            // one-line AI reasoning (null in fallback)

    public PlannerSchedule(String[] orderedErrandIds, double[] estimatedHours,
                           String[] conflictFlags, int errandCount, int conflictCount) {
        this(orderedErrandIds, estimatedHours, conflictFlags, errandCount, conflictCount, null);
    }

    public PlannerSchedule(String[] orderedErrandIds, double[] estimatedHours,
                           String[] conflictFlags, int errandCount, int conflictCount,
                           String aiSummary) {
        this.orderedErrandIds = orderedErrandIds;
        this.estimatedHours = estimatedHours;
        this.conflictFlags = conflictFlags;
        this.errandCount = errandCount;
        this.conflictCount = conflictCount;
        this.aiSummary = aiSummary;
    }

    public String[] getOrderedErrandIds() { return orderedErrandIds; }
    public double[] getEstimatedHours() { return estimatedHours; }
    public String[] getConflictFlags() { return conflictFlags; }
    public int getErrandCount() { return errandCount; }
    public int getConflictCount() { return conflictCount; }
    public String getAiSummary() { return aiSummary; }
}
