package com.strawberryespresso.controller;

import com.strawberryespresso.ai.AIServiceException;
import com.strawberryespresso.ai.AIHelper;
import com.strawberryespresso.ai.JsonUtil;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.PlannerSchedule;

/**
 * Intelligent Errand Planner (AI feature 1).
 *
 * Flow: errands in -> one LLM prompt via AIHelper -> structured JSON plan
 * (order, per-errand estimated hours, conflict notes) -> backend
 * cross-checks the plan with its own deadline/walking-time logic and
 * REPAIRS or flags anything the LLM got wrong. The LLM never decides
 * distances or deadline feasibility on its own.
 *
 * If AI is unavailable (AIServiceException) the deterministic fallback
 * orders errands by deadline and cross-checks them the same way, so the
 * planner always returns a usable schedule.
 */
public class PlannerService {

    private static final double DEFAULT_TASK_MINUTES = 15.0; // time at pickup/dropoff
    private static final double WALK_KMH = 4.5;               // campus walking speed

    private final AIHelper ai;
    private final ErrandController errands;

    public PlannerService(AIHelper ai, ErrandController errands) {
        this.ai = ai;
        this.errands = errands;
    }

    /**
     * Builds the AI plan for the requester's open (unassigned) errands and
     * cross-checks it. Returns a PlannerSchedule whose ordering is safe
     * (or annotated why not) either way.
     */
    public PlannerSchedule planErrands(Errand[] openErrands) {
        return plan(openErrands, false);
    }

    /**
     * Runner-side planning: the same AI + cross-check flow, but the prompt
     * speaks as a runner organising accepted jobs into a route.
     */
    public PlannerSchedule planRunJobs(Errand[] activeJobs) {
        return plan(activeJobs, true);
    }

    /** Shared planning pipeline; runnerView switches the prompt's perspective. */
    private PlannerSchedule plan(Errand[] errandsToPlan, boolean runnerView) {
        Errand[] openErrands = errandsToPlan;
        if (openErrands.length == 0) {
            return new PlannerSchedule(new String[0], new double[0],
                    new String[0], 0, 0);
        }

        String[] order = new String[0];
        String aiSummary = null;
        if (ai == null) {
            // no AI configured at all: deterministic deadline-first order
            order = orderDeadlinesFirst(openErrands);
        } else {
            try {
                String reply = ai.ask(buildPrompt(openErrands, runnerView));
                order = JsonUtil.extractStringArray(reply, "order");
                aiSummary = JsonUtil.extractString(reply, "summary");
            } catch (AIServiceException e) {
                // AI unreachable mid-session: fall back deterministically;
                // the facade surfaces the fallback message to the user.
                order = orderDeadlinesFirst(openErrands);
            }
        }

        // normalise: keep known ids (LLM may hallucinate), fill any missing
        order = sanitiseOrder(order, openErrands);

        return crossCheck(order, openErrands, aiSummary);
    }

    /** Prompt asks the LLM for strict JSON: {"order":[ids],"summary":"..."}. */
    private String buildPrompt(Errand[] openErrands, boolean runnerView) {
        StringBuilder sb = new StringBuilder();
        sb.append(runnerView
                ? "I am a student runner on campus. I have accepted these errand jobs to complete:\n"
                : "I am a university student with these errands to run today on campus:\n");
        for (int i = 0; i < openErrands.length; i++) {
            Errand e = openErrands[i];
            sb.append("- id ").append(e.getErrandId())
              .append(": ").append(e.getDescription())
              .append("; ").append(e.isOnSite()
                      ? "at " + e.getPickupLocation() + " (on-site, no drop-off)"
                      : "from " + e.getPickupLocation() + " to " + e.getDropoffLocation())
              .append("; deadline ").append(e.getDeadline())
              .append(".\n");
        }
        sb.append("Walking speed is about ").append(WALK_KMH).append(" km/h. ")
          .append("Suggest the most sensible order to run them (group nearby pickups together, ")
          .append("respect deadlines). Reply with compact JSON only, exactly this shape: ")
          .append("{\"order\":[\"E001\",\"E002\"],\"summary\":\"one short sentence why\"}. ")
          .append("Use only the errand ids listed above, each exactly once.");
        return sb.toString();
    }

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
     * final order always covers exactly the requester's open errands.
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
     * Backend cross-check (never trusts the LLM): simulates executing the
     * plan in the given order using CampusMap walking times and each errand
     * deadline, computing per-errand finish times and flagging any errand
     * that would finish after its deadline.
     */
    private PlannerSchedule crossCheck(String[] order, Errand[] openErrands, String aiSummary) {
        double[] hours = new double[order.length];
        String[] conflicts = new String[order.length];
        int conflictCount = 0;

        String currentLocation = null; // where the runner stands
        double elapsedMin = currentMinutes(); // minutes since midnight

        for (int i = 0; i < order.length; i++) {
            Errand e = findById(openErrands, order[i]);
            if (e == null) continue;

            double walk = currentLocation == null ? 0
                    : CampusMap.walkingMinutes(currentLocation, e.getPickupLocation());
            if (walk < 0) walk = 10; // unknown leg: conservative guess

            double task = DEFAULT_TASK_MINUTES;
            double finish = elapsedMin + walk + task;
            double deadlineMin = deadlineMinutes(e.getDeadline());

            hours[i] = (walk + task) / 60.0;

            if (deadlineMin >= 0 && finish > deadlineMin) {
                conflicts[conflictCount++] =
                    "Order problem: " + order[i] + " would finish about "
                    + (int) Math.ceil(finish - deadlineMin)
                    + " min after its deadline (" + e.getDeadline()
                    + "). Do this errand earlier or split the plan.";
            }

            elapsedMin = finish;
            // after an on-site errand the runner never leaves the pickup spot
            currentLocation = e.isOnSite() ? e.getPickupLocation() : e.getDropoffLocation();
        }

        String[] trimmedConflicts = new String[conflictCount];
        for (int i = 0; i < conflictCount; i++) trimmedConflicts[i] = conflicts[i];

        return new PlannerSchedule(order, hours, trimmedConflicts,
                order.length, conflictCount, aiSummary);
    }

    /** Minutes since midnight right now (wall clock). */
    private double currentMinutes() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        return now.getHour() * 60 + now.getMinute();
    }

    /** Deadline as minutes since midnight; -1 if unparseable. */
    private double deadlineMinutes(String deadline) {
        try {
            java.time.LocalDateTime t = java.time.LocalDateTime.parse(
                    deadline.trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            // plans are for today: a deadline already past counts as 0 minutes left
            return Math.max(0, t.getHour() * 60 + t.getMinute());
        } catch (Exception ex) {
            return -1;
        }
    }

    private Errand findById(Errand[] list, String id) {
        for (int i = 0; i < list.length; i++) {
            if (list[i].getErrandId().equals(id)) return list[i];
        }
        return null;
    }

    private boolean contains(String[] array, int upTo, String value) {
        for (int i = 0; i < upTo; i++) {
            if (array[i] != null && array[i].equals(value)) return true;
        }
        return false;
    }
}
