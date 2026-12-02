package com.strawberryespresso.controller;

/**
 * Campus location distance data for Smart Runner Matching.
 * Distances are walking times in minutes between campus landmarks
 * (rough estimates for MVP matching; not GPS/route optimisation).
 */
public class CampusMap {

    // Parallel arrays: landmark names and their x/y positions on a rough
    // campus grid (units ~ 100m). Distance = straight-line walk estimate.
    private static final String[] LANDMARKS = {
            "UM Post Office", "KTDI", "KK12", "Perdanaasiswa", "UM Central",
            "DTC", "PJU", "Varsity Mall", "Lecture Hall A", "Faculty of CS"
    };
    private static final double[] X = {1.0, 4.0, 7.5, 4.5, 6.0, 2.0, 3.5, 9.0, 5.5, 1.5};
    private static final double[] Y = {2.0, 7.0, 6.5, 5.0, 4.0, 5.5, 1.5, 3.0, 6.0, 4.5};

    /** All landmark names, for reference/validation. */
    public static String[] getLandmarks() {
        String[] copy = new String[LANDMARKS.length];
        for (int i = 0; i < LANDMARKS.length; i++) copy[i] = LANDMARKS[i];
        return copy;
    }

    /** True if the location is a known campus landmark. */
    public static boolean isKnownLocation(String name) {
        for (int i = 0; i < LANDMARKS.length; i++) {
            if (LANDMARKS[i].equalsIgnoreCase(name == null ? "" : name.trim())) return true;
        }
        return false;
    }

    /**
     * Estimated walking time in minutes between two landmarks
     * (1 grid unit = 5 minutes). Unknown locations return -1.
     */
    public static double walkingMinutes(String from, String to) {
        int a = indexOf(from);
        int b = indexOf(to);
        if (a < 0 || b < 0) return -1;
        double dx = X[a] - X[b];
        double dy = Y[a] - Y[b];
        return Math.round(Math.sqrt(dx * dx + dy * dy) * 5.0 * 10.0) / 10.0;
    }

    private static int indexOf(String name) {
        for (int i = 0; i < LANDMARKS.length; i++) {
            if (LANDMARKS[i].equalsIgnoreCase(name == null ? "" : name.trim())) return i;
        }
        return -1;
    }
}
