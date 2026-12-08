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
 *   proximity 25, workload fit 20, payment 20, urgency 15,
 *   deadline feasibility 10, requester rating 10.
 * Explanations are plain language; ErrandHubService may then have
 * AIHelper rewrite them in friendlier language (scores and ranking are
 * never AI-decided).
 */
public class MatchingService {

    // Category -> rough minutes to complete the job itself
    private static final double CATEGORY_MINUTES_DEFAULT = 15.0;

    private final ErrandController errands;
    private final RatingController ratings;

    public MatchingService(ErrandController errands, RatingController ratings) {
        this.errands = errands;
        this.ratings = ratings;
    }

    /**
     * "Recommended errands": ranks OPEN errands for one runner (runner
     * view) from the origin landmark - normally the runner's detected
     * current location. Excludes the runner's own posted errands; scores
     * each open errand by proximity, workload fit, payment, urgency,
     * deadline feasibility and requester rating. Returns plain-language
     * explanations per errand.
     */
    public MatchResult[] rankErrands(Runner runner, Errand[] openErrands, String origin) {
        MatchResult[] temp = new MatchResult[openErrands.length];
        int n = 0;

        int activeJobs = errands.countActiveByRunner(runner.getUserId());
        double workloadScore = Math.max(0, 20 - activeJobs * 5); // 5 pts per active job

        for (int i = 0; i < openErrands.length; i++) {
            Errand e = openErrands[i];
            if (e.getRequesterId().equals(runner.getUserId())) continue; // own errand
            if (!Errand.STATUS_PENDING.equals(e.getStatus())) continue;  // only open errands

            // --- proximity: origin (detected location) to errand pickup ---
            double walkMin = CampusMap.walkingMinutes(origin, e.getPickupLocation());
            double proximityScore;
            if (walkMin < 0) {
                proximityScore = 12; // unknown location: neutral-ish
            } else {
                proximityScore = Math.max(0, 25 - walkMin * 1.2);
            }

            // --- payment value: RM 3..RM 10+ maps to 6..20 pts ---
            double payScore = Math.min(20, Math.max(6, (e.getPayment() - 1) * 2));

            // --- urgency: urgent errands reward a fast runner ---
            double urgencyScore = e.isUrgent() ? 15 : 6;

            // --- deadline feasibility: can the runner reach pickup in time? ---
            LocalDateTime deadline = parseDeadline(e.getDeadline());
            double deadlineScore;
            if (deadline == null) {
                deadlineScore = 5;
            } else {
                double minutesLeft = (deadline.toLocalTime().toSecondOfDay() / 60.0);
                if (walkMin < 0) {
                    deadlineScore = 5;
                } else if (minutesLeft - walkMin - CATEGORY_MINUTES_DEFAULT > 30) {
                    deadlineScore = 10;
                } else if (minutesLeft - walkMin - CATEGORY_MINUTES_DEFAULT > 0) {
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

            String explanation = buildErrandExplanation(e, walkMin, deadlineScore, avg);
            temp[n++] = new MatchResult(e, Math.round(total * 10.0) / 10.0, explanation);
        }

        return sortByScore(trim(temp, n));
    }

    /** Plain-language reason for one ranked errand (runner view). */
    private String buildErrandExplanation(Errand e, double walkMin,
                                          double deadlineScore, double requesterAvg) {
        String s = e.getErrandId() + ": RM " + String.format("%.2f", e.getPayment());
        if (walkMin >= 0) {
            s += ", about " + walkMin + " min walk to pickup";
        } else {
            s += ", pickup location unknown on the campus map";
        }
        if (e.isUrgent()) s += ", flagged urgent";
        if (requesterAvg > 0) {
            s += ", requester rated " + String.format("%.1f", requesterAvg) + "/5";
        }
        if (deadlineScore == 0) s += " (warning: may not be completable before the deadline)";
        return s + ".";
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
