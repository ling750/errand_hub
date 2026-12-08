package com.strawberryespresso.controller;

import com.strawberryespresso.ai.JsonUtil;
import com.strawberryespresso.fileio.TextFileUtil;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;

/**
 * IP geolocation for the runner-side "Recommended errands" feature.
 * Asks an external HTTP API (no key needed) for this machine's public
 * position, converts it onto the CampusMap grid and snaps it to the
 * nearest landmark. This is an ordinary web API, NOT one of the two AI
 * features. Every failure path degrades gracefully: the runner is simply
 * ranked from "UM Central" (campus centre) with a note explaining why,
 * so the app never crashes and recommendations always work offline.
 */
public class LocationService {

    // Default public IP geolocation endpoint (free, no key). Can be
    // overridden with LOCATION_ENDPOINT= in config.txt.
    private static final String DEFAULT_ENDPOINT =
            "http://ip-api.com/json?fields=status,lat,lon,city";

    // Detections further than this from campus centre are treated as
    // off-campus (IP geolocation is only city-level accurate anyway).
    private static final double MAX_CAMPUS_DISTANCE_M = 1500.0;

    private final String endpoint;
    private boolean available = true;   // false once a call has failed (offline)

    public LocationService() {
        this.endpoint = loadEndpoint();
    }

    private String loadEndpoint() {
        String[] lines = TextFileUtil.readLines("config.txt");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            int eq = line.indexOf('=');
            if (eq > 0 && "LOCATION_ENDPOINT".equalsIgnoreCase(line.substring(0, eq).trim())
                    && !line.substring(eq + 1).trim().isEmpty()) {
                return line.substring(eq + 1).trim();
            }
        }
        return DEFAULT_ENDPOINT;
    }

    /** True until a call has failed; the facade uses this to skip retries offline. */
    public boolean isAvailable() {
        return available;
    }

    /**
     * One detection attempt. Always returns a usable result: the detected
     * landmark, or "UM Central" with a note explaining the fallback.
     */
    public Detection detect() {
        String json = httpGet();
        if (json == null) {
            return fallback("Location service unavailable - ranking from UM Central.");
        }

        String status = JsonUtil.extractString(json, "status");
        double lat = JsonUtil.extractDouble(json, "lat");
        double lon = JsonUtil.extractDouble(json, "lon");
        String city = JsonUtil.extractString(json, "city");

        if (status == null || !"success".equalsIgnoreCase(status)
                || Double.isNaN(lat) || Double.isNaN(lon)) {
            return fallback("Location service returned no position - ranking from UM Central.");
        }

        double metres = CampusMap.metresFromCampusCentre(lat, lon);
        if (metres > MAX_CAMPUS_DISTANCE_M) {
            String km = String.format("%.1f", metres / 1000.0);
            String where = (city == null || city.isEmpty()) ? "off campus" : "in " + city;
            return fallback("Detected " + where + " (" + km + " km from UM) - ranking from UM Central.");
        }

        String landmark = CampusMap.nearestLandmark(lat, lon);
        return new Detection(landmark,
                "Detected near " + landmark
                        + (city == null || city.isEmpty() ? "" : " (" + city + ")") + ".");
    }

    private Detection fallback(String note) {
        available = false;
        return new Detection("UM Central", note);
    }

    /** GET the endpoint; null on any failure (offline, timeout, bad reply). */
    private String httpGet() {
        if (!available) {
            return null; // skip the network call once it has failed
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(endpoint).toURL().openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000); // location must answer fast,
            conn.setReadTimeout(5000);    // unlike the AI helper's 60 s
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

    /**
     * Result of one detection: a campus landmark plus a user-facing note
     * (detected where / why the fallback was used). Plain fields, no
     * collections.
     */
    public static class Detection {
        public final String landmark;
        public final String note;

        public Detection(String landmark, String note) {
            this.landmark = landmark;
            this.note = note;
        }
    }
}
