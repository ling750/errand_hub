package com.strawberryespresso.controller;

/**
 * Campus location distance data for Smart Runner Matching.
 * Distances are walking times in minutes between campus landmarks
 * (rough estimates for MVP matching; not GPS/route optimisation).
 */

import java.util.ArrayList;
import java.util.List;

public class CampusMap {

    // Parallel arrays: landmark names and their x/y positions.
    // 1 grid unit = approximately 100 metres.
    private static final String[] LANDMARKS = {
        // 1. Faculty (17)
        "Faculty of Computer Science & Information Technology",
        "Faculty of Languages & Linguistics",
        "Faculty of Built Environment",
        "Faculty of Engineering",
        "Faculty of Education",
        "Faculty of Law",
        "Faculty of Business & Economics",
        "Faculty of Arts & Social Sciences",
        "Faculty of Science",
        "Faculty of Creative Arts",
        "Faculty of Sport & Exercise Sciences",
        "Faculty of Medicine",
        "Faculty of Dentistry",
        "Faculty of Pharmacy",
        "Academy of Islamic Studies",
        "Academy of Malay Studies",
        "Centre for Foundation Studies",

        // 2. Residential College (14)
        "KK1", "KK2", "KK3", "KK4", "KK5", "KK6", "KK7",
        "KK8", "KK9", "KK10", "KK11", "KK12", "KK13", "KTD1",

        // 3. Other (16)
        "UM Central", "UM Post Office", "Perdanasiswa", "DTC",
        "PJU", "Varsity Mall", "Lecture Hall A", "Main Library",
        "New Chancellery", "Masjid Al-Rahman", "UM Arena",
        "Varsity Lake", "HIR Building", "UMMC", "PJ Gate", "KL Gate"
    };

    private static final String[] CATEGORIES = {
        // Faculty (17)
        "Faculty", "Faculty", "Faculty", "Faculty", "Faculty",
        "Faculty", "Faculty", "Faculty", "Faculty", "Faculty",
        "Faculty", "Faculty", "Faculty", "Faculty", "Faculty",
        "Faculty", "Faculty",

        // Residential College (14)
        "Residential College", "Residential College",
        "Residential College", "Residential College",
        "Residential College", "Residential College",
        "Residential College", "Residential College",
        "Residential College", "Residential College",
        "Residential College", "Residential College",
        "Residential College", "Residential College",

        // Other (16)
        "Other", "Other", "Other", "Other", "Other",
        "Other", "Other", "Other", "Other", "Other",
        "Other", "Other", "Other", "Other", "Other", "Other"
    };

    private static final double[] X = {
        // Faculty (17)
        1.5, 1.8, 2.5, 3.5, 3.0, 3.8, 4.2, 5.2, 5.8,
        6.5, 7.8, 4.5, 5.0, 5.4, 8.5, 8.0, 6.2,

        // Residential College (14)
        4.8, 5.5, 3.2, 3.6, 6.8, 4.0, 4.2,
        6.2, 9.2, 8.8, 6.6, 7.5, 5.2, 4.0,

        // Other (16)
        6.0, 1.0, 4.5, 2.0, 3.5, 9.0, 5.5, 5.0,
        2.5, 9.8, 8.3, 3.5, 6.3, 4.3, 0.8, 10.2
    };

    private static final double[] Y = {
        // Faculty (17)
        4.5, 3.8, 4.8, 3.5, 6.2, 6.8, 6.0, 5.2, 4.5,
        3.5, 4.2, 1.0, 1.3, 1.6, 7.8, 7.2, 5.8,

        // Residential College (14)
        5.5, 6.2, 7.2, 7.6, 6.0, 2.2, 7.5,
        6.8, 5.5, 6.2, 5.6, 6.5, 1.8, 7.0,

        // Other (16)
        4.0, 2.0, 5.0, 5.5, 1.5, 3.0, 6.0, 4.8,
        5.8, 6.8, 4.3, 5.0, 4.8, 0.8, 3.2, 6.5
    };

    // Validate data consistency when the class is loaded.
    static {
        if (LANDMARKS.length != CATEGORIES.length ||
            LANDMARKS.length != X.length ||
            LANDMARKS.length != Y.length) {
            throw new IllegalStateException(
                "CampusMap arrays have different lengths."
            );
        }

        for (int i = 0; i < LANDMARKS.length; i++) {
            for (int j = i + 1; j < LANDMARKS.length; j++) {
                if (LANDMARKS[i].equalsIgnoreCase(LANDMARKS[j])) {
                    throw new IllegalStateException(
                        "Duplicate landmark: " + LANDMARKS[i]
                    );
                }
            }
        }
    }

    // Return available categories.
    public static String[] getCategories() {
        return new String[]{
            "Faculty",
            "Residential College",
            "Other"
        };
    }

    // Return landmarks belonging to a category.
    public static String[] getLandmarksByCategory(String category) {

        if (category == null || category.trim().isEmpty()) {
            return new String[0];
        }

        List<String> matches = new ArrayList<>();

        for (int i = 0; i < LANDMARKS.length; i++) {
            if (CATEGORIES[i].equalsIgnoreCase(category.trim())) {
                matches.add(LANDMARKS[i]);
            }
        }

        return matches.toArray(new String[0]);
    }

    // Return all landmark names.
    public static String[] getLandmarks() {
        return LANDMARKS.clone();
    }

    // Check whether a landmark exists.
    public static boolean isKnownLocation(String name) {
        return indexOf(name) >= 0;
    }

    /**
     * Estimate walking time between two landmarks.
     * 1 grid unit = 5 minutes.
     * Unknown locations return -1.
     */
    public static double walkingMinutes(String from, String to) {

        int a = indexOf(from);
        int b = indexOf(to);

        if (a < 0 || b < 0) {
            return -1;
        }

        double dx = X[a] - X[b];
        double dy = Y[a] - Y[b];

        double distance = Math.sqrt(dx * dx + dy * dy);

        return Math.round(distance * 5.0 * 10.0) / 10.0;
    }

    // Find landmark index.
    private static int indexOf(String name) {

        if (name == null || name.trim().isEmpty()) {
            return -1;
        }

        String searchName = name.trim();

        for (int i = 0; i < LANDMARKS.length; i++) {
            if (LANDMARKS[i].equalsIgnoreCase(searchName)) {
                return i;
            }
        }

        return -1;
    }
}

