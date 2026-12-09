package com.strawberryespresso.model;

/** One errand posted by a Requester and optionally accepted by a Runner. */
public class Errand {

    // Errand lifecycle statuses: Pending -> Accepted -> Completed;
    // the requester may cancel from Pending/Accepted -> Cancelled
    // (never after completion, when payment becomes due);
    // payment and rating state live in payments.txt / ratings.txt
    public static final String STATUS_PENDING = "Pending";
    public static final String STATUS_ACCEPTED = "Accepted";
    public static final String STATUS_COMPLETED = "Completed";
    public static final String STATUS_CANCELLED = "Cancelled";

    /** Drop-off sentinel for errands done entirely at the pickup location
     *  (e.g. parcel collection, queuing) - no delivery leg. */
    public static final String DROP_OFF_SAME = "Same as pickup";

    private String errandId;
    private String requesterId;
    private String runnerId;      // null/empty while unassigned
    private String category;      // e.g. Parcel pickup, Food pickup, Grocery, Item delivery, Queuing
    private String description;
    private String pickupLocation;
    private String dropoffLocation;
    private String deadline;      // yyyy-MM-dd HH:mm
    private double payment;       // agreed amount, simulated
    private String status;
    private boolean urgent;       // requester-flagged: needs immediate attention
    private String completedAt;   // yyyy-MM-dd HH:mm when the runner completed it;
                                  // empty for errands not yet completed (and for
                                  // legacy completed rows created before this field)

    public Errand(String errandId, String requesterId, String category, String description,
                  String pickupLocation, String dropoffLocation, String deadline, double payment,
                  boolean urgent) {
        this.errandId = errandId;
        this.requesterId = requesterId;
        this.category = category;
        this.description = description;
        this.pickupLocation = pickupLocation;
        this.dropoffLocation = dropoffLocation;
        this.deadline = deadline;
        this.payment = payment;
        this.urgent = urgent;
        this.status = STATUS_PENDING;
    }

    public String getErrandId() { return errandId; }
    public String getRequesterId() { return requesterId; }
    public String getRunnerId() { return runnerId; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public String getPickupLocation() { return pickupLocation; }
    public String getDropoffLocation() { return dropoffLocation; }
    /** True when the whole errand happens at the pickup location. */
    public boolean isOnSite() { return DROP_OFF_SAME.equals(dropoffLocation); }
    public String getDeadline() { return deadline; }
    public double getPayment() { return payment; }
    public String getStatus() { return status; }
    public boolean isUrgent() { return urgent; }
    /** Completion timestamp "yyyy-MM-dd HH:mm", or "" when unknown/not completed. */
    public String getCompletedAt() { return completedAt == null ? "" : completedAt; }

    public void setRunnerId(String runnerId) { this.runnerId = runnerId; }
    public void setStatus(String status) { this.status = status; }
    public void setUrgent(boolean urgent) { this.urgent = urgent; }
    public void setCompletedAt(String completedAt) {
        this.completedAt = completedAt == null ? "" : completedAt;
    }

    // cloud-sync merge support: rebuild a record from its stored line
    public void setCategory(String category) { this.category = category; }
    public void setDescription(String description) { this.description = description; }
    public void setPickupLocation(String pickupLocation) { this.pickupLocation = pickupLocation; }
    public void setDropoffLocation(String dropoffLocation) { this.dropoffLocation = dropoffLocation; }
    public void setDeadline(String deadline) { this.deadline = deadline; }
    public void setPayment(double payment) { this.payment = payment; }
}
