package com.strawberryespresso.model;

/** Structured plan produced by the Intelligent Errand Planner (Phase 3). */
public class PlannerSchedule {

    private String[] orderedErrandIds;   // recommended execution order
    private double[] estimatedHours;     // per-errand estimates (parallel arrays)
    private String[] conflictFlags;      // human-readable conflict warnings
    private int errandCount;
    private int conflictCount;

    public PlannerSchedule(String[] orderedErrandIds, double[] estimatedHours,
                           String[] conflictFlags, int errandCount, int conflictCount) {
        this.orderedErrandIds = orderedErrandIds;
        this.estimatedHours = estimatedHours;
        this.conflictFlags = conflictFlags;
        this.errandCount = errandCount;
        this.conflictCount = conflictCount;
    }

    public String[] getOrderedErrandIds() { return orderedErrandIds; }
    public double[] getEstimatedHours() { return estimatedHours; }
    public String[] getConflictFlags() { return conflictFlags; }
    public int getErrandCount() { return errandCount; }
    public int getConflictCount() { return conflictCount; }
}
