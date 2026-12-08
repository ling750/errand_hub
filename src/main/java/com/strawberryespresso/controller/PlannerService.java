package com.strawberryespresso.controller;

import com.strawberryespresso.ai.AIServiceException;
import com.strawberryespresso.ai.AIHelper;
import com.strawberryespresso.ai.JsonUtil;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.PlannerSchedule;

/**
 * Intelligent Errand Planner (AI feature 1), runner route view.
 *
 * Flow: accepted jobs in -> a DETERMINISTIC fact sheet is computed first
 * (travel times from the runner's location to each pickup in the chosen
 * travel mode, same-pickup pairs, drop-off chains, nearby stops, current
 * clock time) -> one LLM prompt with those facts -> structured JSON
 * {"order","instructions","summary"} -> the backend sanitises the order
 * and cross-checks every deadline/travel time itself. The LLM only words
 * the instructions; it never decides distances, times or feasibility.
 *
 * Actions (grouping consecutive errands that share one pickup landmark)
 * are computed in Java, never by the LLM. When AI is offline the
 * deadline-first order still gets the same grouping and deterministic
 * instructions, so the runner always sees a complete step list.
 */
public class PlannerService {

    private static final double DEFAULT_TASK_MINUTES = 15.0; // time at pickup/dropoff
    private static final double WALK_KMH = 4.5;               // speed hint for the prompt
    private static final double NEARBY_MINUTES = 5.0;         // "nearby" relationship threshold

    private final AIHelper ai;
    private final ErrandController errands;
    private final RouteService routes;

    public PlannerService(AIHelper ai, ErrandController errands, RouteService routes) {
        this.ai = ai;
        this.errands = errands;
        this.routes = routes;
    }

    /**
     * Runner-side planning: organises the runner's ACCEPTED jobs into
     * actions (stops) with a numbered instruction list, starting from the
     * runner's current location in the given travel mode (origin + note
     * come from LocationService detection at the facade).
     */
    public PlannerSchedule planRunJobs(Errand[] activeJobs, String origin, String originNote,
                                       String travelMode) {
        if (activeJobs.length == 0) {
            return emptySchedule(origin, originNote);
        }

        String mode = travelMode == null ? RouteService.MODE_WALK : travelMode;

        String[] order;
        String aiSummary = null;
        String[] aiInstructions = null;
        boolean aiUsed = false;
        if (ai == null) {
            // no AI configured at all: deterministic deadline-first order
            order = orderDeadlinesFirst(activeJobs);
        } else {
            try {
                String reply = ai.ask(buildPrompt(activeJobs, origin, mode));
                order = JsonUtil.extractStringArray(reply, "order");
                aiInstructions = JsonUtil.extractStringArray(reply, "instructions");
                aiSummary = JsonUtil.extractString(reply, "summary");
                aiUsed = true;
            } catch (AIServiceException e) {
                // AI unreachable mid-session: fall back deterministically
                order = orderDeadlinesFirst(activeJobs);
            }
        }

        // normalise: keep known ids (LLM may hallucinate), fill any missing
        order = sanitiseOrder(order, activeJobs);

        return crossCheck(order, activeJobs, aiInstructions, aiSummary, aiUsed,
                origin, originNote, mode);
    }

    private PlannerSchedule emptySchedule(String origin, String originNote) {
        return new PlannerSchedule(new String[0], new double[0],
                new String[0], new double[0], new double[0], new int[0],
                new String[0], 0, 0, 0, null, false, origin, originNote);
    }

    // ---- fact sheet + prompt ----

    /**
     * Builds the prompt from a deterministically precomputed fact sheet:
     * current clock time, per-errand pickup travel times, and the
     * location relationships (same pickup, drop-off chains, same
     * drop-off, nearby stops). The LLM's job is only to order the jobs
     * and word the instructions using these verified facts.
     */
    private String buildPrompt(Errand[] jobs, String origin, String mode) {
        String start = origin == null || origin.isEmpty() ? "UM Central" : origin;

        StringBuilder sb = new StringBuilder();
        sb.append("I am a student runner on campus, currently at ").append(start)
          .append(", travelling by ").append(mode)
          .append(". It is now ").append(PlannerSchedule.clockText(currentMinutes()))
          .append(". I have accepted these errand jobs to complete:\n");
        for (int i = 0; i < jobs.length; i++) {
            Errand e = jobs[i];
            sb.append("- id ").append(e.getErrandId())
              .append(": ").append(e.getCategory()).append(" - ").append(e.getDescription())
              .append("; ").append(e.isOnSite()
                      ? "at " + e.getPickupLocation() + " (on-site, no drop-off)"
                      : "from " + e.getPickupLocation() + " to " + e.getDropoffLocation())
              .append("; pays RM ").append(String.format("%.2f", e.getPayment()))
              .append("; deadline ").append(e.getDeadline());
            double toPickup = routes.travelMinutes(start, e.getPickupLocation(), mode);
            if (toPickup >= 0) {
                sb.append(" (about ").append(minutesText(toPickup)).append(" ").append(mode)
                  .append(" from me to the pickup point");
            }
            sb.append(")\n");
        }

        appendRelationshipFacts(sb, jobs, start, mode);

        sb.append("Suggest the most sensible order (group pickups at the same or nearby ")
          .append("locations, respect deadlines). Then write the instructions: one short ")
          .append("imperative line per stop, each citing the travel time, which errands ")
          .append("share that stop, and any deadline it must beat.\n")
          .append("Reply with compact JSON only, exactly this shape: ")
          .append("{\"order\":[\"E001\",\"E002\"],\"instructions\":[\"1. Go to X (5 min ")
          .append("cycle); do E001 and E002 (30 min total); E001 due 5pm.\",\"2. ...\"],")
          .append("\"summary\":\"one short sentence why\"}. ")
          .append("Use only the errand ids listed above, each exactly once; the ")
          .append("instructions list must have one entry per distinct stop.");
        return sb.toString();
    }

    /**
     * The location-relationship facts (deterministic loops): errands
     * sharing one pickup, drop-off chains (A's drop-off is B's pickup),
     * errands sharing a drop-off, and nearby stop pairs (<= 5 min apart
     * in the travel mode).
     */
    private void appendRelationshipFacts(StringBuilder sb, Errand[] jobs,
                                         String start, String mode) {
        // same pickup landmark
        for (int i = 0; i < jobs.length; i++) {
            for (int j = i + 1; j < jobs.length; j++) {
                if (jobs[i].getPickupLocation().equalsIgnoreCase(jobs[j].getPickupLocation())) {
                    sb.append("- NOTE: ").append(jobs[i].getErrandId()).append(" and ")
                      .append(jobs[j].getErrandId()).append(" both pick up at ")
                      .append(jobs[i].getPickupLocation())
                      .append(" - one stop can cover both.\n");
                }
                // same drop-off landmark (different errands, not both on-site)
                if (!jobs[i].isOnSite() && !jobs[j].isOnSite()
                        && jobs[i].getDropoffLocation().equalsIgnoreCase(jobs[j].getDropoffLocation())) {
                    sb.append("- NOTE: ").append(jobs[i].getErrandId()).append(" and ")
                      .append(jobs[j].getErrandId()).append(" both drop off at ")
                      .append(jobs[i].getDropoffLocation()).append(".\n");
                }
            }
        }
        // chains: A's drop-off is B's pickup (on the way)
        for (int i = 0; i < jobs.length; i++) {
            if (jobs[i].isOnSite()) continue;
            for (int j = 0; j < jobs.length; j++) {
                if (i == j) continue;
                if (jobs[i].getDropoffLocation().equalsIgnoreCase(jobs[j].getPickupLocation())) {
                    sb.append("- NOTE: drop off ").append(jobs[i].getErrandId()).append(" at ")
                      .append(jobs[i].getDropoffLocation()).append(", which is exactly where ")
                      .append(jobs[j].getErrandId()).append(" is picked up - same trip.\n");
                }
            }
        }
        // nearby pairs (pickup->pickup or dropoff->pickup within threshold)
        for (int i = 0; i < jobs.length; i++) {
            for (int j = i + 1; j < jobs.length; j++) {
                if (jobs[i].getPickupLocation().equalsIgnoreCase(jobs[j].getPickupLocation())) {
                    continue; // already reported as same-pickup
                }
                double p = routes.travelMinutes(jobs[i].getPickupLocation(),
                        jobs[j].getPickupLocation(), mode);
                if (p >= 0 && p <= NEARBY_MINUTES) {
                    sb.append("- NOTE: ").append(jobs[i].getErrandId()).append(" and ")
                      .append(jobs[j].getErrandId()).append(" have pickups only ")
                      .append(minutesText(p)).append(" apart (")
                      .append(jobs[i].getPickupLocation()).append(" / ")
                      .append(jobs[j].getPickupLocation()).append(") - easy to combine.\n");
                }
            }
        }
    }

    // ---- ordering ----

    /** Deadline-earliest-first order used when AI is unavailable. */
    private String[] orderDeadlinesFirst(Errand[] openErrands) {
        Errand[] copy = new Errand[openErrands.length];
        for (int i = 0; i < openErrands.length; i++) copy[i] = openErrands[i];

        for (int i = 0; i < copy.length - 1; i++) { // selection sort by deadline
            int earliest = i;
            for (int j = i + 1; j < copy.length; j++) {
                if (copy[j].getDeadline().compareTo(copy[earliest].getDeadline()) < 0) earliest = j;
            }
            if (earliest != i) {
                Errand t = copy[i]; copy[i] = copy[earliest]; copy[earliest] = t;
            }
        }

        String[] ids = new String[copy.length];
        for (int i = 0; i < copy.length; i++) ids[i] = copy[i].getErrandId();
        return ids;
    }

    /**
     * Drops ids the LLM invented and appends any errands it skipped, so the
     * final order always covers exactly the runner's accepted jobs.
     */
    private String[] sanitiseOrder(String[] order, Errand[] openErrands) {
        String[] cleaned = new String[openErrands.length];
        int n = 0;
        for (int i = 0; i < order.length && n < cleaned.length; i++) {
            Errand e = findById(openErrands, order[i]);
            if (e != null && !contains(cleaned, n, order[i])) {
                cleaned[n++] = order[i];
            }
        }
        for (int i = 0; i < openErrands.length; i++) {
            if (!contains(cleaned, n, openErrands[i].getErrandId())) {
                cleaned[n++] = openErrands[i].getErrandId();
            }
        }
        return cleaned;
    }

    /**
     * Groups the final order into ACTIONS: consecutive errands whose
     * pickup is the same landmark share one stop (one trip there covers
     * all of them). Deterministic - never the LLM's call.
     */
    private int[] assignActions(Errand[] jobs, String[] order) {
        int[] assignment = new int[order.length];
        int action = 0;
        for (int i = 0; i < order.length; i++) {
            if (i > 0) {
                Errand prev = findById(jobs, order[i - 1]);
                Errand cur = findById(jobs, order[i]);
                if (prev == null || cur == null
                        || !prev.getPickupLocation().equalsIgnoreCase(cur.getPickupLocation())) {
                    action++;
                }
            }
            assignment[i] = action;
        }
        return assignment;
    }

    /**
     * Backend cross-check (never trusts the LLM): simulates executing the
     * plan in the given order using RouteService travel times (measured
     * routes when online, calibrated formula offline) in the runner's
     * travel mode, plus each errand deadline, computing per-errand travel
     * legs, finish times and deadline conflicts. The action grouping is
     * computed here too, and the instruction list is the AI's wording
     * when available and complete, otherwise deterministic text.
     */
    private PlannerSchedule crossCheck(String[] order, Errand[] jobs, String[] aiInstructions,
                                       String aiSummary, boolean aiUsed, String origin,
                                       String originNote, String mode) {
        double[] minutes = new double[order.length];
        String[] conflicts = new String[order.length]; // per-row, null = no conflict
        double[] travelLegs = new double[order.length];
        double[] finishTimes = new double[order.length];
        int conflictCount = 0;

        int[] assignment = assignActions(jobs, order);
        int actionCount = order.length == 0 ? 0 : assignment[order.length - 1] + 1;

        String currentLocation = (origin == null || origin.isEmpty()) ? null : origin;
        double elapsedMin = currentMinutes(); // minutes since midnight

        for (int i = 0; i < order.length; i++) {
            Errand e = findById(jobs, order[i]);
            if (e == null) continue;

            double travel;
            if (i > 0 && assignment[i] == assignment[i - 1]) {
                travel = 0; // same stop as the previous errand: already there
            } else {
                travel = currentLocation == null ? 0
                        : routes.travelMinutes(currentLocation, e.getPickupLocation(), mode);
                if (travel < 0) travel = 10; // unknown leg: conservative guess
            }

            double task = DEFAULT_TASK_MINUTES;
            double finish = elapsedMin + travel + task;
            double deadlineMin = deadlineMinutes(e.getDeadline());

            minutes[i] = travel + task;
            travelLegs[i] = travel;
            finishTimes[i] = finish;

            if (deadlineMin >= 0 && finish > deadlineMin) {
                conflicts[i] =
                    "Would finish about " + (int) Math.ceil(finish - deadlineMin)
                    + " min after its deadline (" + e.getDeadline()
                    + "). Do this errand earlier or split the plan.";
                conflictCount++;
            }

            elapsedMin = finish;
            // after an on-site errand the runner never leaves the pickup spot
            currentLocation = e.isOnSite() ? e.getPickupLocation() : e.getDropoffLocation();
        }

        String[] instructions = buildInstructions(jobs, order, assignment, actionCount,
                travelLegs, finishTimes, mode, aiInstructions, aiUsed);
        return new PlannerSchedule(order, minutes, conflicts, travelLegs, finishTimes,
                assignment, instructions, order.length, conflictCount, actionCount,
                aiSummary, aiUsed, origin, originNote);
    }

    /**
     * The numbered step list: one instruction per action. Uses the AI's
     * wording when it supplied the right count (padded/truncated to the
     * real action count, missing entries replaced deterministically);
     * otherwise fully deterministic text from the verified backend data.
     */
    private String[] buildInstructions(Errand[] jobs, String[] order, int[] assignment,
                                       int actionCount, double[] travelLegs,
                                       double[] finishTimes, String mode,
                                       String[] aiInstructions, boolean aiUsed) {
        String[] result = new String[actionCount];
        for (int a = 0; a < actionCount; a++) {
            result[a] = deterministicInstruction(jobs, order, assignment, actionCount,
                    travelLegs, finishTimes, mode, a);
        }
        if (aiUsed && aiInstructions != null && aiInstructions.length > 0) {
            for (int a = 0; a < actionCount; a++) {
                String text = a < aiInstructions.length ? aiInstructions[a] : null;
                if (text != null && !text.trim().isEmpty()) {
                    result[a] = stripListNumber(text.trim());
                }
            }
        }
        return result;
    }

    /** The UI adds its own step numbers; the AI's "1. " prefix is stripped. */
    private static String stripListNumber(String text) {
        int dot = 0;
        while (dot < text.length() && (Character.isDigit(text.charAt(dot)) || text.charAt(dot) == '.')) {
            dot++;
        }
        // only strip when it looks like "1." (digits then a dot, then a space)
        if (dot > 0 && dot < text.length() && text.charAt(dot) == ' ' && text.charAt(dot - 1) == '.') {
            return text.substring(dot + 1).trim();
        }
        return text;
    }

    /**
     * One deterministic instruction for action a: where to go, how long
     * the travel is, which errands share the stop, total time, finish
     * clock time and the earliest deadline the stop must beat.
     */
    private String deterministicInstruction(Errand[] jobs, String[] order, int[] assignment,
                                            int actionCount, double[] travelLegs,
                                            double[] finishTimes, String mode, int a) {
        // collect this action's errand indexes in the order
        int[] rows = new int[order.length];
        int n = 0;
        double finish = 0;
        double travel = 0;
        String pickup = null;
        String earliestDeadline = null;
        double dropoffTravel = 0;
        String dropoff = null;

        for (int i = 0; i < order.length; i++) {
            if (assignment[i] != a) continue;
            rows[n++] = i;
            Errand e = findById(jobs, order[i]);
            if (e == null) continue;
            travel += travelLegs[i]; // only the first leg is real travel; see below
            if (pickup == null) {
                pickup = e.getPickupLocation();
                travel = travelLegs[i];
            }
            finish = Math.max(finish, finishTimes[i]);
            if (earliestDeadline == null || e.getDeadline().compareTo(earliestDeadline) < 0) {
                earliestDeadline = e.getDeadline();
            }
            if (!e.isOnSite()) {
                dropoff = e.getDropoffLocation();
                dropoffTravel = routes.travelMinutes(e.getPickupLocation(),
                        e.getDropoffLocation(), mode);
            }
        }

        StringBuilder s = new StringBuilder();
        s.append("Go to ").append(pickup == null ? "the pickup point" : pickup)
          .append(travel > 0 ? " (about " + minutesText(travel) + " " + mode + ")" : "");
        if (n == 1) {
            Errand e = findById(jobs, order[rows[0]]);
            s.append("; do ").append(e == null ? order[rows[0]] : e.getErrandId());
        } else {
            s.append("; do ").append(n).append(" errands there (");
            for (int k = 0; k < n; k++) {
                if (k > 0) s.append(", ");
                s.append(order[rows[k]]);
            }
            s.append(") - one stop covers all");
        }
        if (dropoff != null) {
            s.append("; drop off at ").append(dropoff);
            if (dropoffTravel > 0) s.append(" (about ").append(minutesText(dropoffTravel))
              .append(" ").append(mode).append(" on the way");
            s.append(")");
        }
        if (earliestDeadline != null) {
            s.append("; earliest deadline ").append(earliestDeadline);
        }
        if (finish > 0) {
            s.append(". Done by about ").append(PlannerSchedule.clockText(finish));
        }
        return s.toString();
    }

    // ---- small helpers ----

    /** Minutes spelled out for prompt/instruction text: "18 min" / "1 h 30 min". */
    private static String minutesText(double minutes) {
        long total = Math.round(minutes);
        long h = total / 60;
        long m = total % 60;
        if (h == 0) return m + " min";
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }

    /** Minutes since midnight right now (wall clock). */
    private double currentMinutes() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        return now.getHour() * 60 + now.getMinute();
    }

    /**
     * Deadline as absolute minutes from midnight of TODAY, so multi-day
     * deadlines (tomorrow, next week) compare correctly against the current
     * time instead of colliding with today's time-of-day. -1 if unparseable.
     */
    private double deadlineMinutes(String deadline) {
        try {
            java.time.LocalDateTime dl = java.time.LocalDateTime.parse(deadline.trim(),
                    java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            java.time.LocalDateTime todayMidnight =
                    java.time.LocalDate.now().atStartOfDay();
            java.time.Duration delta = java.time.Duration.between(todayMidnight, dl);
            if (delta.isNegative()) {
                return 0; // deadline already in the past: always conflicts
            }
            return delta.toMinutes();
        } catch (Exception e) {
            return -1; // unparseable: do not flag
        }
    }

    private Errand findById(Errand[] list, String id) {
        for (int i = 0; i < list.length; i++) {
            if (list[i].getErrandId().equals(id)) return list[i];
        }
        return null;
    }

    private boolean contains(String[] list, int n, String id) {
        for (int i = 0; i < n; i++) {
            if (list[i].equals(id)) return true;
        }
        return false;
    }
}
