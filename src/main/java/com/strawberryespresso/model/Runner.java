package com.strawberryespresso.model;

/** Subclass of User whose default dashboard is oriented to accepting errands. */
public class Runner extends User {

    private boolean available;

    public Runner(String userId, String name, String password, String activeRole) {
        super(userId, name, password, activeRole);
        this.available = true;
    }

    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }

    @Override
    public String getDashboardSummary() {
        return "Runner " + name + " (" + userId + ") - "
                + (available ? "available" : "unavailable")
                + ", accepting errands for payment";
    }

    @Override
    public User createSwappedRole() {
        Requester r = new Requester(userId, name, password, ROLE_REQUESTER);
        r.setBaseLocation(baseLocation);
        r.setPhotoPath(this.getPhotoPath());
        return r;
    }
}
