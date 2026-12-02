package com.strawberryespresso.model;

/** Simulated payment record (agreed amount + status; no real gateway). */
public class Payment {

    public static final String STATUS_UNPAID = "Unpaid";
    public static final String STATUS_PAID = "Paid";

    private String errandId;
    private String requesterId;
    private String runnerId;
    private double amount;
    private String status;

    public Payment(String errandId, String requesterId, String runnerId, double amount) {
        this.errandId = errandId;
        this.requesterId = requesterId;
        this.runnerId = runnerId;
        this.amount = amount;
        this.status = STATUS_UNPAID;
    }

    public String getErrandId() { return errandId; }
    public String getRequesterId() { return requesterId; }
    public String getRunnerId() { return runnerId; }
    public double getAmount() { return amount; }
    public String getStatus() { return status; }
    public void markPaid() { this.status = STATUS_PAID; }
}
