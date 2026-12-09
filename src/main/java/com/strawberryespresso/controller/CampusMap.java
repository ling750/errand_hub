package com.strawberryespresso.controller;

/**
 * Campus location data for Smart Runner Matching and the location-based
 * "Recommended errands". Every landmark position is derived from real
 * coordinates (OpenStreetMap plus verified lookups), placed on a grid
 * anchored at UM Central: 1 grid unit = 100 metres, +x = east,
 * +y = north. Walking times = straight-line distance x 1.4 detour factor
 * (calibrated against real campus routes, e.g. Main Library to FSKTM
 * ~14 min, PJ Gate to KL Gate ~24 min) at 80 m/min (~4.8 km/h student
 * pace), plus a 400 m gate detour when exactly one endpoint is outside
 * the campus fence (KK9, KK13 sit on public roads in PJ). This fence
 * crossing is the one shape of route a straight-line model cannot
 * capture, so it is added explicitly.
 */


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
        2.25, 3.56, 8.01, 8.25, 4.59, 14.24, 6.87, 7.06, 5.94,
        9.75, 13.21, 5.14, 5.26, 4.04, 10.44, 3.79, 11.24,

        // Residential College (14)
        12.32, 9.96, 2.08, 3.71, 12.79, 8.14, 3.60,
        2.04, -2.11, 2.41, 13.76, 14.01, -9.28, 14.10,

        // Other (16)
        6.00, 8.25, 8.33, 9.93, 8.25, 8.25, 10.55, 5.99,
        7.87, 16.00, 12.75, 10.30, 9.24, 2.85, 2.85, 16.19
    };

    private static final double[] Y = {
        // Faculty (17)
        11.33, 5.59, -1.44, 1.80, 3.17, 1.37, 1.57, 6.07, 4.96,
        4.06, 12.97, -2.52, -6.47, -2.41, 16.95, 9.57, 4.65,

        // Residential College (14)
        0.80, 0.17, 7.02, 7.78, 10.26, -2.27, 8.17,
        13.60, 3.00, 13.41, 13.26, 9.08, 3.10, 9.50,

        // Other (16)
        4.00, 3.96, 3.26, 4.88, 3.96, 3.96, 5.17, 4.14,
        4.96, -0.40, 13.90, 1.91, 5.64, -3.47, -2.07, 1.36
    };

    // Real-world calibration of the grid so a GPS/IP position can be mapped
    // onto it. ANCHOR_I is "UM Central" (grid 6.0, 4.0); 1 grid unit = 100 m.
    // Longitude degrees are shorter than latitude degrees at this latitude,
    // so the lon conversion scales by cos(latitude).
    private static final int ANCHOR_I = 31;                 // "UM Central" index
    private static final double ANCHOR_LAT = 3.12109;       // UM Central real latitude
    private static final double ANCHOR_LON = 101.65363;     // UM Central real longitude
    private static final double METRES_PER_UNIT = 100.0;    // grid unit size in metres
    private static final double WALK_SPEED_M_PER_MIN = 80.0; // ~4.8 km/h student pace
    private static final double WALK_DETOUR_FACTOR = 1.4;    // footpaths are not straight lines
    private static final double FENCE_CROSS_PENALTY_M = 400.0; // gate detour for outside-fence colleges
    private static final double LAT_M_PER_DEG = 110574.0;   // metres per latitude degree
    private static final double LON_M_PER_DEG
            = 111320.0 * Math.cos(Math.toRadians(ANCHOR_LAT)); // metres per longitude degree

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

        String[] temp = new String[LANDMARKS.length];
        int count = 0;

        for (int i = 0; i < LANDMARKS.length; i++) {
            if (CATEGORIES[i].equalsIgnoreCase(category.trim())) {
                temp[count++] = LANDMARKS[i];
            }
        }

        String[] matches = new String[count];
        for (int i = 0; i < count; i++) {
            matches[i] = temp[i];
        }
        return matches;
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
     * Estimate walking time between two landmarks: straight-line distance
     * x 1.4 detour factor (campus footpaths are not straight lines) at
     * 80 m/min (~4.8 km/h), plus a 400 m gate detour when exactly one
     * endpoint is a college outside the campus fence (KK9, KK13) - the
     * walker must leave and re-enter through a gate. Calibrated against
     * real campus routes. Unknown locations return -1.
     */
    public static double walkingMinutes(String from, String to) {

        int a = indexOf(from);
        int b = indexOf(to);

        if (a < 0 || b < 0) {
            return -1;
        }

        double dx = X[a] - X[b];
        double dy = Y[a] - Y[b];

        double straightMetres = Math.sqrt(dx * dx + dy * dy) * METRES_PER_UNIT;
        double walkingMetres = straightMetres * WALK_DETOUR_FACTOR;

        boolean crossFence = isOutsideFence(a) ^ isOutsideFence(b);
        if (crossFence) {
            walkingMetres += FENCE_CROSS_PENALTY_M;
        }

        return Math.round(walkingMetres / WALK_SPEED_M_PER_MIN * 10.0) / 10.0;
    }

    /** KK9 and KK13 sit outside the campus fence, on public roads. */
    private static boolean isOutsideFence(int index) {
        String n = LANDMARKS[index];
        return "KK9".equals(n) || "KK13".equals(n);
    }

    /**
     * Nearest landmark to a real-world latitude/longitude, by straight-line
     * distance on the calibrated grid. Used by LocationService to snap an
     * IP-detected position onto the campus map. Returns "UM Central" for
     * null/NaN coordinates (never crashes the caller).
     */
    public static String nearestLandmark(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) {
            return LANDMARKS[ANCHOR_I];
        }
        double gx = toGridX(lat, lon);
        double gy = toGridY(lat, lon);

        int best = ANCHOR_I;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < LANDMARKS.length; i++) {
            double dx = X[i] - gx;
            double dy = Y[i] - gy;
            double d = Math.sqrt(dx * dx + dy * dy);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return LANDMARKS[best];
    }

    /**
     * Real-world coordinate of a landmark (its calibrated grid position
     * mapped back to latitude/longitude). RouteService uses these to query
     * the routing API for measured distances. Null for an unknown name.
     */
    public static double[] landmarkLatLon(String name) {
        int i = indexOf(name);
        if (i < 0) return null;
        double lat = ANCHOR_LAT + (Y[i] - Y[ANCHOR_I]) * METRES_PER_UNIT / LAT_M_PER_DEG;
        double lon = ANCHOR_LON + (X[i] - X[ANCHOR_I]) * METRES_PER_UNIT / LON_M_PER_DEG;
        return new double[]{lat, lon};
    }

    /**
     * Straight-line distance between two landmarks in metres, including the
     * 400 m fence-crossing penalty when exactly one endpoint is outside the
     * campus fence. RouteService uses this as the offline estimate when the
     * routing API is unreachable. -1 when either landmark is unknown.
     */
    public static double straightMetres(String from, String to) {
        int a = indexOf(from);
        int b = indexOf(to);
        if (a < 0 || b < 0) return -1;

        double dx = X[a] - X[b];
        double dy = Y[a] - Y[b];
        double metres = Math.sqrt(dx * dx + dy * dy) * METRES_PER_UNIT;
        if (isOutsideFence(a) ^ isOutsideFence(b)) {
            metres += FENCE_CROSS_PENALTY_M;
        }
        return metres;
    }

    /**
     * Straight-line distance from the detected position to the centre of
     * campus (UM Central), in metres. LocationService uses this to reject
     * detections that are clearly off campus.
     */
    public static double metresFromCampusCentre(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) {
            return Double.MAX_VALUE;
        }
        double dx = (X[ANCHOR_I] - toGridX(lat, lon)) * METRES_PER_UNIT;
        double dy = (Y[ANCHOR_I] - toGridY(lat, lon)) * METRES_PER_UNIT;
        return Math.sqrt(dx * dx + dy * dy);
    }

    // Grid position of a real-world coordinate, relative to the anchor.
    private static double toGridX(double lat, double lon) {
        double east = (lon - ANCHOR_LON) * LON_M_PER_DEG;
        return X[ANCHOR_I] + east / METRES_PER_UNIT;
    }

    private static double toGridY(double lat, double lon) {
        double north = (lat - ANCHOR_LAT) * LAT_M_PER_DEG;
        return Y[ANCHOR_I] + north / METRES_PER_UNIT;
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

