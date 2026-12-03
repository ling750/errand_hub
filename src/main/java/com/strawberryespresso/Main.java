package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.MatchResult;
import com.strawberryespresso.model.PlannerSchedule;
import com.strawberryespresso.model.User;

/**
 * Entry point for Campus Errand Hub (Track 5, Team Strawberry Espresso).
 * Runs the 10-step workflow end to end with sample users, shows the
 * Intelligent Errand Planner and AI-enhanced matching explanations, then
 * deliberately triggers every custom exception to demonstrate they are
 * caught safely. First run seeds the data files; later runs reload them.
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("=========================================");
        System.out.println("  Campus Errand Hub - Team Strawberry Espresso");
        System.out.println("  Track 5: Business & Productivity");
        System.out.println("=========================================");

        ErrandHubService hub = new ErrandHubService();
        boolean fresh = hub.myPostedErrands("yihan").length == 0; // seed user not loaded yet

        if (fresh) {
            demoFullWorkflow(hub);
            demoPlanner(hub);
            demoExceptions(hub);
            System.out.println();
            System.out.println("Sample data written to data/*.txt - run again to see it reload.");
        } else {
            System.out.println("Loaded from .txt: " + hub.browseOpenErrands().length + " open errand(s).");
            System.out.println("(Delete the data/ folder to rerun the full demo.)");
        }
    }

    /**
     * Intelligent Errand Planner demo: posts several errands, asks the AI
     * for an execution order, and shows the backend's cross-checked result.
     */
    private static void demoPlanner(ErrandHubService hub) {
        System.out.println();
        System.out.println("=== INTELLIGENT ERRAND PLANNER (AI + backend cross-check) ===");
        try {
            hub.createErrand("yihan", "Food pickup",
                    "Lunch box from Perdanaasiswa cafeteria", "Perdanaasiswa", "KTDI",
                    "2026-12-10 13:00", 4.00);
            hub.createErrand("yihan", "Printing",
                    "Print thesis chapter at DTC print shop", "DTC", "KTDI",
                    "2026-12-10 12:00", 3.00);
            hub.createErrand("yihan", "Grocery",
                    "Snacks from the Varsity Mall mini market", "Varsity Mall", "KTDI",
                    "2026-12-10 17:00", 6.00);

            PlannerSchedule plan = hub.planMyErrands("yihan");
            System.out.println("AI mode: " + (hub.isAiAvailable() ? "ONLINE" : "FALLBACK"));
            if (plan.getAiSummary() != null) {
                System.out.println("AI reasoning: " + plan.getAiSummary());
            }
            System.out.println("Recommended order (cross-checked by backend):");
            for (int i = 0; i < plan.getErrandCount(); i++) {
                System.out.println("    " + (i + 1) + ". " + plan.getOrderedErrandIds()[i]
                        + "  (~" + String.format("%.1f", plan.getEstimatedHours()[i]) + " h)");
            }
            if (plan.getConflictCount() == 0) {
                System.out.println("No deadline conflicts detected.");
            } else {
                for (int i = 0; i < plan.getConflictCount(); i++) {
                    System.out.println("    [!] " + plan.getConflictFlags()[i]);
                }
            }
            System.out.println("Every AI reply for this plan is logged to ai_log.txt.");
        } catch (InvalidInputException | BusinessRuleException ex) {
            System.out.println("Planner demo skipped: " + ex.getMessage());
        }
    }

    /** Walks the 10-step workflow end to end with two sample users. */
    private static void demoFullWorkflow(ErrandHubService hub) {
        System.out.println();
        System.out.println("=== FULL WORKFLOW DEMO (10 steps) ===");
        try {
            // step 1: requester creates an errand
            hub.register("yihan", "Leow Yi Han", "pass123", false, "KTDI");
            hub.register("elin", "Elin Lim", "pass123", true, "UM Post Office");
            hub.register("xinjun", "Cheng Xin Jun", "pass123", true, "Perdanaasiswa");
            System.out.println("[1] Registered yihan (Requester), elin & xinjun (Runners)");

            Errand e = hub.createErrand("yihan", "Parcel pickup",
                    "Collect parcel from UM post office", "UM Post Office", "KTDI",
                    "2026-12-10 17:00", 5.00);
            System.out.println("[2] Created errand " + e.getErrandId());

            // steps 3-4: matching ranks runners (deterministic score, AI explanation)
            MatchResult[] ranked = hub.recommendRunners(e.getErrandId());
            System.out.println("[3] Recommended runners (score by backend, wording by AI):");
            for (int i = 0; i < ranked.length; i++) {
                System.out.println("    " + (i + 1) + ". " + ranked[i].getRunner().getName()
                        + "  score " + ranked[i].getScore());
                System.out.println("       " + ranked[i].getExplanation());
            }

            // step 5: top runner accepts
            String runnerId = ranked[0].getRunner().getUserId();
            hub.acceptErrand(runnerId, e.getErrandId());
            System.out.println("[4] " + ranked[0].getRunner().getName() + " accepted "
                    + e.getErrandId());

            // step 6: requester confirms
            hub.confirmAcceptance("yihan", e.getErrandId());
            System.out.println("[5] Requester confirmed the acceptance");

            // step 7: runner updates status
            hub.startErrand(runnerId, e.getErrandId());
            hub.completeErrand(runnerId, e.getErrandId());
            System.out.println("[6] Runner started and completed the errand");

            // step 8: payment recorded
            hub.recordPayment("yihan", e.getErrandId());
            hub.markPaid("yihan", e.getErrandId());
            System.out.println("[7] Payment recorded and marked Paid (RM " + e.getPayment() + ")");

            // step 9: rating
            hub.rateRunner("yihan", e.getErrandId(), 5, "Fast and friendly");
            System.out.println("[8] Requester rated the runner 5 stars");

            System.out.println("[9] Runner earnings: RM " + hub.myEarnings(runnerId));

            // role switching demo
            User swapped = hub.switchRole("yihan");
            System.out.println("[10] yihan switched role, now: " + swapped.getDashboardSummary());
            hub.switchRole("yihan"); // switch back for a clean state
        } catch (InvalidInputException | BusinessRuleException | ErrandNotFoundException ex) {
            System.out.println("Unexpected: " + ex.getMessage());
        }
    }

    /** Deliberately triggers every custom exception; each is caught, app survives. */
    private static void demoExceptions(ErrandHubService hub) {
        System.out.println();
        System.out.println("=== EXCEPTION HANDLING DEMO (each caught, program survives) ===");
        try {
            hub.createErrand("yihan", "Food pickup", "Lunch from cafeteria",
                    "Mars", "KTDI", "2026-12-10 17:00", 5.00);
        } catch (InvalidInputException | BusinessRuleException ex) {
            System.out.println("[InvalidInputException] " + ex.getMessage());
        }
        try {
            hub.createErrand("yihan", "Food pickup", "Lunch",
                    "KTDI", "DTC", "2020-01-01 10:00", 5.00);
        } catch (InvalidInputException | BusinessRuleException ex) {
            System.out.println("[InvalidInputException] " + ex.getMessage());
        }
        try {
            hub.createErrand("yihan", "Food pickup", "Lunch",
                    "KTDI", "DTC", "2026-12-10 17:00", 5000.00);
        } catch (InvalidInputException | BusinessRuleException ex) {
            System.out.println("[InvalidInputException] " + ex.getMessage());
        }
        try {
            hub.acceptErrand("yihan", "E001");
        } catch (BusinessRuleException ex) {
            System.out.println("[BusinessRuleException] " + ex.getMessage());
        } catch (ErrandNotFoundException ex) {
            System.out.println("[ErrandNotFoundException] " + ex.getMessage());
        }
        try {
            hub.acceptErrand("elin", "E999");
        } catch (BusinessRuleException ex) {
            System.out.println("[BusinessRuleException] " + ex.getMessage());
        } catch (ErrandNotFoundException ex) {
            System.out.println("[ErrandNotFoundException] " + ex.getMessage());
        }
        try {
            hub.rateRunner("yihan", "E001", 9, "too many stars");
        } catch (InvalidInputException ex) {
            System.out.println("[InvalidInputException] " + ex.getMessage());
        } catch (BusinessRuleException | ErrandNotFoundException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
        System.out.println("All exceptions handled gracefully - program still running.");
    }
}
