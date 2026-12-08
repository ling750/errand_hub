package com.strawberryespresso.model;

/** Subclass of User whose default dashboard is oriented to posting errands. */
public class Requester extends User {

    public Requester(String userId, String name, String password, String activeRole) {
        super(userId, name, password, activeRole);
    }

    @Override
    public String getDashboardSummary() {
        return "Requester " + name + " (" + userId + ") - post errands, track progress, rate runners";
    }

    @Override
    public User createSwappedRole() {
        Runner r = new Runner(userId, name, password, ROLE_RUNNER);
        r.setBaseLocation(baseLocation);
        r.setPhotoPath(this.getPhotoPath());
        return r;
    }
}
