package com.strawberryespresso.controller;

import com.strawberryespresso.ai.JsonUtil;
import com.strawberryespresso.fileio.TextFileUtil;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;

/**
 * Measured travel times between campus landmarks. Asks the public OSRM
 * routing server (OpenStreetMap data, no key) for the real routed distance
 * between two landmarks, caches every measured pair in
 * data/walk_times.txt and never asks the network twice. Travel mode
 * (walking / cycling / driving) applies its own realistic speed to the
 * measured distance: the public OSRM server aliases all profiles to the
 * same road network, so the METRES are mode-independent and only the
 * speed differs (verified 2026-12-08: foot/bike/car replies identical).
 * When the router is unreachable the calibrated straight-line formula
 * (CampusMap) is used per mode instead, so the app works fully offline.
 * Ordinary web API, NOT one of the two AI features.
 */
public class RouteService {

    /** Travel modes a runner can move around campus in. */
    public static final String MODE_WALK = "Walking";
    public static final String MODE_BIKE = "Cycling";
    public static final String MODE_DRIVE = "Driving";
    private static final String[] MODES = {MODE_WALK, MODE_BIKE, MODE_DRIVE};

    // Realistic campus speeds in metres/minute. Cycling is the most
    // realistic "vehicle" mode here: UM campus is largely pedestrian
    // (one-way roads, parking), so driving between interior landmarks
    // gains little over walking.
    private static final double SPEED_WALK = 80.0;   // ~4.8 km/h
    private static final double SPEED_BIKE = 250.0;  // ~15 km/h
    private static final double SPEED_DRIVE = 333.0; // ~20 km/h on campus roads

    // Detour factor shared with the CampusMap walking model, applied to
    // the straight-line fallback when the router is unreachable.
    private static final double FALLBACK_DETOUR = 1.4;

    private static final String CACHE_FILE = "data/walk_times.txt";
    private static final int MAX_CACHE = 2000; // cached pairs, plain array

    // Default public OSRM demo server (free, no key). Can be overridden
    // with ROUTE_ENDPOINT= in config.txt.
    private static final String DEFAULT_ENDPOINT = "http://router.project-osrm.org";

    private final String endpoint;

    // Cache of measured legs: from|to|metres (mode-independent).
    private final String[] cacheFrom = new String[MAX_CACHE];
    private final String[] cacheTo = new String[MAX_CACHE];
    private final double[] cacheMetres = new double[MAX_CACHE];
    private int cacheCount = 0;

    private boolean available = true; // false once the router has failed

    public RouteService() {
        this.endpoint = loadEndpoint();
        loadCache();
    }

    /** Travel modes offered in the UI pickers. */
    public static String[] getModes() {
        return MODES.clone();
    }

    public static boolean isKnownMode(String mode) {
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].equalsIgnoreCase(mode)) return true;
        }
        return false;
    }

    /** Default speed for a mode (m/min); walking for unknown input. */
    private static double speedFor(String mode) {
        if (MODE_BIKE.equalsIgnoreCase(mode)) return SPEED_BIKE;
        if (MODE_DRIVE.equalsIgnoreCase(mode)) return SPEED_DRIVE;
        return SPEED_WALK;
    }

    /**
     * Travel time in minutes between two landmarks for one mode. Uses the
     * cached OSRM measurement when present, otherwise asks the router once
     * and caches it; the calibrated formula is the fallback. Unknown
     * landmarks return -1 (same contract as CampusMap.walkingMinutes).
     */
    public double travelMinutes(String from, String to, String mode) {
        if (MODE_WALK.equalsIgnoreCase(mode) && !isRouterUsed()) {
            // offline and never measured: behave exactly like the old model
            return CampusMap.walkingMinutes(from, to);
        }

        int hit = findCached(from, to);
        double metres;
        if (hit >= 0) {
            metres = cacheMetres[hit];
        } else {
            metres = measureMetres(from, to);
            if (metres < 0) {
                metres = CampusMap.straightMetres(from, to) * FALLBACK_DETOUR; // formula fallback
            }
            if (metres > 0) {
                putCached(from, to, metres);
            }
        }
        if (metres <= 0) return -1;
        return Math.round(metres / speedFor(mode) * 10.0) / 10.0;
    }

    /**
     * Walking minutes kept for exact compatibility with the previous
     * model's calibrated detour behaviour (planner prompt wording).
     */
    public double walkingMinutes(String from, String to) {
        return travelMinutes(from, to, MODE_WALK);
    }

    /** True until the router has failed once; callers can note offline use. */
    public boolean isRouterUsed() {
        return available;
    }

    /**
     * Asks OSRM for the routed distance; returns -1 on any failure so the
     * caller falls back to the formula. Distances, not durations, are
     * cached: the public server aliases profiles, so its durations do not
     * reflect walking/cycling and we apply our own speeds instead.
     */
    private double measureMetres(String from, String to) {
        if (!available) return -1;
        double[] a = CampusMap.landmarkLatLon(from);
        double[] b = CampusMap.landmarkLatLon(to);
        if (a == null || b == null) return -1;

        String url = endpoint + "/route/v1/driving/"
                + String.format(java.util.Locale.US, "%.6f,%.6f;%.6f,%.6f",
                        a[1], a[0], b[1], b[0])
                + "?overview=false";
        String json = httpGet(url);
        if (json == null) {
            available = false; // offline: stop retrying, use the formula
            return -1;
        }

        String code = JsonUtil.extractString(json, "code");
        if (code == null || !"Ok".equals(code)) return -1;
        double metres = JsonUtil.extractDouble(json, "distance");
        if (metres <= 0 || Double.isNaN(metres)) return -1;
        return metres;
    }

    /** GET the URL; null on any failure (offline, timeout, bad reply). */
    private String httpGet(String url) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000); // routing must answer fast,
            conn.setReadTimeout(8000);    // it is a background bonus
            conn.setRequestProperty("Accept", "application/json");

            if (conn.getResponseCode() != 200) {
                return null;
            }

            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String loadEndpoint() {
        String[] lines = TextFileUtil.readLines("config.txt");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            int eq = line.indexOf('=');
            if (eq > 0 && "ROUTE_ENDPOINT".equalsIgnoreCase(line.substring(0, eq).trim())
                    && !line.substring(eq + 1).trim().isEmpty()) {
                return line.substring(eq + 1).trim();
            }
        }
        return DEFAULT_ENDPOINT;
    }

    // ---- cache (plain arrays + counter, course rules) ----

    private int findCached(String from, String to) {
        for (int i = 0; i < cacheCount; i++) {
            if (cacheFrom[i].equalsIgnoreCase(from) && cacheTo[i].equalsIgnoreCase(to)) {
                return i;
            }
        }
        return -1;
    }

    private void putCached(String from, String to, double metres) {
        if (cacheCount >= MAX_CACHE) return; // full: keep using what we have
        cacheFrom[cacheCount] = from;
        cacheTo[cacheCount] = to;
        cacheMetres[cacheCount] = metres;
        cacheCount++;
        saveCache();
    }

    private void loadCache() {
        String[] lines = TextFileUtil.readLines(CACHE_FILE);
        for (int i = 0; i < lines.length && cacheCount < MAX_CACHE; i++) {
            if (lines[i].trim().isEmpty()) continue;
            String[] f = TextFileUtil.splitFields(lines[i]);
            if (f.length >= 3) {
                try {
                    double metres = Double.parseDouble(f[2].trim());
                    if (metres > 0) {
                        cacheFrom[cacheCount] = f[0];
                        cacheTo[cacheCount] = f[1];
                        cacheMetres[cacheCount] = metres;
                        cacheCount++;
                    }
                } catch (NumberFormatException ignore) {
                    // skip corrupt row
                }
            }
        }
    }

    private void saveCache() {
        String[] lines = new String[cacheCount];
        for (int i = 0; i < cacheCount; i++) {
            lines[i] = TextFileUtil.joinFields(new String[]{
                    cacheFrom[i], cacheTo[i], String.valueOf(cacheMetres[i])});
        }
        TextFileUtil.writeLines(CACHE_FILE, lines);
    }
}
