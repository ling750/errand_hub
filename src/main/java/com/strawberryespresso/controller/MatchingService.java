package com.strawberryespresso.controller;

import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.MatchResult;
import com.strawberryespresso.model.Runner;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Smart Matching - deterministic weighted scoring (NO LLM here).
 * "Recommended errands" (runner view) ranks open errands for one runner
 * from a given origin landmark (the runner's detected current location):
 *   payment 25, proximity 25, workload fit 20, deadline 10,
 *   urgency 10, requester rating 10 (payment outweighs urgency, HL).
 * Explanations state the to-pickup time and the total completion time
 * (pickup -> task -> drop-off) in the chosen travel mode.
 * Travel times come from RouteService (measured OSRM routes when online,
 * calibrated formula offline) for the runner's chosen travel mode.
 * Explanations are plain language; ErrandHubService may then have
 * AIHelper rewrite them in friendlier language (scores and ranking are
 * never AI-decided).
 */
public class MatchingService {

    // Category -> rough minutes to complete the job itself
    private static final double CATEGORY_MINUTES_DEFAULT = 15.0;

    // Score weights (sum 100): payment 25 > urgency 10 (HL: price should
    // beat urgency), proximity 25, workload fit 20, deadline 10,
    // requester rating 10.
    private static final double WEIGHT_PROXIMITY = 25.0;
    private static final double WEIGHT_WORKLOAD = 20.0;
    private static final double WEIGHT_PAYMENT = 25.0;
    private static final double WEIGHT_URGENCY = 10.0;
    private static final double WEIGHT_DEADLINE = 10.0;
    private static final double WEIGHT_REQUESTER = 10.0;

    private final ErrandController errands;
    private final RatingController ratings;
    private final RouteService routes;

    public MatchingService(ErrandController errands, RatingController ratings, RouteService routes) {
        this.errands = errands;
        this.ratings = ratings;
        this.routes = routes;
    }

    /**
     * "Recommended errands": ranks OPEN errands for one runner (runner
     * view) from the origin landmark - normally the runner's detected
     * current location, in the runner's chosen travel mode. Excludes the
     * runner's own posted errands; scores each open errand by proximity,
     * workload fit, payment, urgency, deadline feasibility and requester
     * rating. Returns plain-language explanations per errand.
     */
    public MatchResult[] rankErrands(Runner runner, Errand[] openErrands, String origin,
                                     String travelMode) {
        MatchResult[] temp = new MatchResult[openErrands.length];
        int n = 0;

        int activeJobs = errands.countActiveByRunner(runner.getUserId());
        double workloadScore = Math.max(0, 20 - activeJobs * 5); // 5 pts per active job

        for (int i = 0; i < openErrands.length; i++) {
            Errand e = openErrands[i];
            if (e.getRequesterId().equals(runner.getUserId())) continue; // own errand
            if (!Errand.STATUS_PENDING.equals(e.getStatus())) continue;  // only open errands

            // --- proximity: origin (detected location) to errand pickup ---
            double travelMin = routes.travelMinutes(origin, e.getPickupLocation(), travelMode);
            double proximityScore;
            if (travelMin < 0) {
                proximityScore = 12; // unknown location: neutral-ish
            } else {
                proximityScore = Math.max(0, WEIGHT_PROXIMITY - travelMin * 1.2);
            }

            // --- payment value: RM 3..RM 10+ maps to 10..25 pts ---
            double payScore = Math.min(WEIGHT_PAYMENT,
                    Math.max(10, (e.getPayment() - 1) * 2.5));

            // --- urgency: a small boost, never more than the payment signal ---
            double urgencyScore = e.isUrgent() ? WEIGHT_URGENCY : WEIGHT_URGENCY * 0.6;

            // --- deadline feasibility: can the runner reach pickup in time? ---
            LocalDateTime deadline = parseDeadline(e.getDeadline());
            double deadlineScore;
            if (deadline == null) {
                deadlineScore = 5;
            } else {
                double minutesLeft = (deadline.toLocalTime().toSecondOfDay() / 60.0);
                if (travelMin < 0) {
                    deadlineScore = 5;
                } else if (minutesLeft - travelMin - CATEGORY_MINUTES_DEFAULT > 30) {
                    deadlineScore = WEIGHT_DEADLINE;
                } else if (minutesLeft - travelMin - CATEGORY_MINUTES_DEFAULT > 0) {
                    deadlineScore = 6;
                } else {
                    deadlineScore = 0; // cannot make it in time
                }
            }

            // --- requester rating: reliable requesters are nicer to work for ---
            double avg = ratings.averageStarsFor(e.getRequesterId());
            double requesterScore = (avg == 0.0) ? 5 : avg * 2; // 10 for 5 stars, 5 neutral

            double total = workloadScore + proximityScore + payScore
                    + urgencyScore + deadlineScore + requesterScore;

            String explanation = buildErrandExplanation(e, travelMin, travelMode,
                    deadlineScore, avg);
            temp[n++] = new MatchResult(e, Math.round(total * 10.0) / 10.0, explanation);
        }

        return sortByScore(trim(temp, n));
    }

    /**
     * Plain-language reason for one ranked errand (runner view). States
     * explicitly: (1) travel time from the runner's location to the
     * pickup, (2) total time to complete (to pickup, do the task, then to
     * drop-off — the drop-off leg is part of the job), and (3) the
     * payment. HL: these three facts must be visible on every
     * recommendation, spelled out in minutes (never the bare "m" unit).
     */
    private String buildErrandExplanation(Errand e, double travelMin, String travelMode,
                                          double deadlineScore, double requesterAvg) {
        String verb = RouteService.MODE_BIKE.equalsIgnoreCase(travelMode)
                ? "cycle" : RouteService.MODE_DRIVE.equalsIgnoreCase(travelMode)
                ? "drive" : "walk";

        // total completion time: to pickup, do the task, then to drop-off
        double dropoffMin = e.isOnSite() ? 0
                : routes.travelMinutes(e.getPickupLocation(), e.getDropoffLocation(), travelMode);
        if (dropoffMin < 0) dropoffMin = 10; // unknown leg: conservative guess
        double totalMin = (travelMin < 0 ? 10 : travelMin) + CATEGORY_MINUTES_DEFAULT + dropoffMin;

        StringBuilder s = new StringBuilder();
        s.append(e.getErrandId()).append(" pays RM ")
          .append(String.format("%.2f", e.getPayment()));
        if (travelMin >= 0) {
            s.append(", about ").append(minutesText(travelMin)).append(" ").append(verb)
             .append(" from your location to the pickup point");
        } else {
            s.append(", pickup location unknown on the campus map");
        }
        s.append("; total time to complete the errand about ").append(minutesText(totalMin))
          .append(e.isOnSite()
                  ? " (the whole job is on-site at the pickup)"
                  : " (to the pickup, do the task, then about ")
          .append(e.isOnSite() ? "" : minutesText(dropoffMin) + " " + verb + " to the drop-off)");
        if (e.isUrgent()) s.append(", flagged urgent");
        if (requesterAvg > 0) {
            s.append(", requester rated ").append(String.format("%.1f", requesterAvg)).append("/5");
        }
        if (deadlineScore == 0) s.append(" (warning: may not be completable before the deadline)");
        return s.toString() + ".";
    }

    /** Minutes spelled out: "18 min" / "1 h 30 min" / "2 h" (never bare "m"). */
    private static String minutesText(double minutes) {
        long total = Math.round(minutes);
        long h = total / 60;
        long m = total % 60;
        if (h == 0) return m + " min";
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }

    private MatchResult[] sortByScore(MatchResult[] list) {
        // simple selection sort, descending by score (arrays only)
        for (int i = 0; i < list.length - 1; i++) {
            int best = i;
            for (int j = i + 1; j < list.length; j++) {
                if (list[j].getScore() > list[best].getScore()) best = j;
            }
            if (best != i) {
                MatchResult t = list[i];
                list[i] = list[best];
                list[best] = t;
            }
        }
        return list;
    }

    private MatchResult[] trim(MatchResult[] temp, int n) {
        MatchResult[] result = new MatchResult[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
    }

    private LocalDateTime parseDeadline(String raw) {
        try {
            return LocalDateTime.parse(raw.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        } catch (Exception e) {
            return null;
        }
    }
}
