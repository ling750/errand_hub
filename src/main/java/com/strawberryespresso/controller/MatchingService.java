package com.strawberryespresso.controller;

import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.MatchResult;
import com.strawberryespresso.model.Runner;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Smart Matching - deterministic weighted scoring (NO LLM here).
 * "Recommended errands" (runner view) ranks open errands for one runner:
 *   proximity 25, workload fit 20, payment 20, urgency 15,
 *   deadline feasibility 10, requester rating 10.
 * The legacy runner-for-errand ranking (availability 25, workload 20,
 * proximity 25, urgency 10, deadline fit 10, rating 10) is kept for the
 * report's UML history but no longer surfaced in the UI.
 * Explanations are plain language; ErrandHubService may then have
 * AIHelper rewrite them in friendlier language (scores and ranking are
 * never AI-decided).
 */
public class MatchingService {

    // Category -> rough minutes to complete the job itself
    private static final double CATEGORY_MINUTES_DEFAULT = 15.0;

    private final UserController users;
    private final ErrandController errands;
    private final RatingController ratings;

    public MatchingService(UserController users, ErrandController errands, RatingController ratings) {
        this.users = users;
        this.errands = errands;
        this.ratings = ratings;
    }

    /**
     * Ranks all available runners (excluding the errand's requester) for the
     * given errand.
     */
    public MatchResult[] rankRunners(Errand errand) {
        return rankRunners(errand, users.getAllRunners());
    }

    /**
     * "Recommended errands": ranks OPEN errands for one runner (runner
     * view). Excludes the runner's own posted errands and errands already
     * saved as Accepted elsewhere; scores each open errand by proximity,
     * workload fit, payment, urgency, deadline feasibility and requester
     * rating. Returns plain-language explanations per errand.
     */
    public MatchResult[] rankErrands(Runner runner, Errand[] openErrands) {
        MatchResult[] temp = new MatchResult[openErrands.length];
        int n = 0;

        int activeJobs = errands.countActiveByRunner(runner.getUserId());
        double workloadScore = Math.max(0, 20 - activeJobs * 5); // 5 pts per active job

        for (int i = 0; i < openErrands.length; i++) {
            Errand e = openErrands[i];
            if (e.getRequesterId().equals(runner.getUserId())) continue; // own errand
            if (!Errand.STATUS_PENDING.equals(e.getStatus())) continue;  // only open errands

            // --- proximity: runner base to errand pickup ---
            double walkMin = CampusMap.walkingMinutes(runner.getBaseLocation(), e.getPickupLocation());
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

    /** Overload taking the runner list directly (avoids a controller dependency cycle). */
    public MatchResult[] rankRunners(Errand errand, Runner[] runners) {
        MatchResult[] temp = new MatchResult[runners.length];
        int n = 0;

        LocalDateTime deadline = parseDeadline(errand.getDeadline());
        double minutesLeft = deadline == null ? 9999
                : (deadline.toLocalTime().toSecondOfDay() / 60.0);

        for (int i = 0; i < runners.length; i++) {
            Runner r = runners[i];
            if (r.getUserId().equals(errand.getRequesterId())) continue; // own errand
            if (!r.isAvailable()) continue;

            // --- availability & workload ---
            int activeJobs = errands.countActiveByRunner(r.getUserId());
            double workloadScore = Math.max(0, 20 - activeJobs * 5); // 5 pts per active job

            // --- proximity: runner base to errand pickup ---
            double walkMin = CampusMap.walkingMinutes(r.getBaseLocation(), errand.getPickupLocation());
            double proximityScore;
            if (walkMin < 0) {
                proximityScore = 12; // unknown location: neutral-ish
            } else {
                proximityScore = Math.max(0, 25 - walkMin * 1.2);
            }

            // --- urgency: minutes until deadline ---
            double urgencyScore = minutesLeft > 240 ? 4 : 10;

            // --- deadline compatibility: enough time to reach pickup? ---
            double deadlineScore;
            if (walkMin < 0) {
                deadlineScore = 5;
            } else if (minutesLeft - walkMin - CATEGORY_MINUTES_DEFAULT > 30) {
                deadlineScore = 10;
            } else if (minutesLeft - walkMin - CATEGORY_MINUTES_DEFAULT > 0) {
                deadlineScore = 6;
            } else {
                deadlineScore = 0; // cannot make it in time
            }

            // --- rating history ---
            double avg = ratings.averageStarsFor(r.getUserId());
            double ratingScore = (avg == 0.0) ? 5 : avg * 2; // 10 for 5 stars, 5 neutral

            double total = 25 + workloadScore + proximityScore + urgencyScore
                    + deadlineScore + ratingScore;

            String explanation = buildExplanation(r, activeJobs, walkMin, avg, deadlineScore);
            temp[n++] = new MatchResult(r, Math.round(total * 10.0) / 10.0, explanation);
        }

        return sortByScore(trim(temp, n));
    }

    private String buildExplanation(Runner r, int activeJobs, double walkMin,
                                    double avgStars, double deadlineScore) {
        String s = r.getName() + ": available now";
        s += activeJobs == 0 ? ", no active jobs" : ", " + activeJobs + " active job(s)";
        if (walkMin >= 0) {
            s += ", about " + walkMin + " min walk to pickup";
        } else {
            s += ", location not set";
        }
        if (avgStars > 0) {
            s += ", rated " + String.format("%.1f", avgStars) + "/5";
        }
        if (deadlineScore == 0) s += " (warning: may not finish before deadline)";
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
