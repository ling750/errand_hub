package com.strawberryespresso.model;

/**
 * Abstract parent for all users.
 * One account holds BOTH roles; activeRole records which dashboard
 * is currently active. Subclasses override getDashboardSummary()
 * and createSwappedRole().
 */
public abstract class User {

    public static final String ROLE_REQUESTER = "REQUESTER";
    public static final String ROLE_RUNNER = "RUNNER";

    protected String userId;
    protected String name;
    protected String password;
    protected String activeRole;      // ROLE_REQUESTER or ROLE_RUNNER
    protected String baseLocation;    // campus landmark, used for matching proximity
    protected String photoPath = "";

    protected User(String userId, String name, String password, String activeRole) {
        this.userId = userId;
        this.name = name;
        this.password = password;
        this.activeRole = activeRole;
        this.baseLocation = "";
        this.photoPath = "";
    }

    public String getUserId() { return userId; }
    public String getName() { return name; }
    public String getActiveRole() { return activeRole; }
    public void setActiveRole(String role) { this.activeRole = role; }
    public String getBaseLocation() { return baseLocation; }
    public void setBaseLocation(String baseLocation) { this.baseLocation = baseLocation; }
    public void setName(String name) { this.name = name; }
    public String getPhotoPath() { return photoPath == null ? "" : photoPath; }
    public void setPhotoPath(String photoPath) { this.photoPath = (photoPath == null) ? "" : photoPath; }

    public boolean isRunnerRoleActive() {
        return ROLE_RUNNER.equals(activeRole);
    }

    public boolean checkPassword(String attempt) {
        return password != null && password.equals(attempt);
    }

    /** Password exposed for file persistence only; never display it in the UI. */
    public String getPasswordForFile() { return password; }

    /** Password write-back used only by the cloud-sync merge. */
    public void setPasswordForFile(String password) { this.password = password; }

    /** Polymorphic dashboard summary; overridden by each subclass. */
    public abstract String getDashboardSummary();

    /**
     * Returns a copy of this user as the opposite type, carrying the same
     * identity (id, name, password) and flipped activeRole. Used for role
     * switching; overridden by each subclass (polymorphism demo).
     */
    public abstract User createSwappedRole();
}
