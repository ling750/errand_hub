package com.strawberryespresso.ui;

import com.strawberryespresso.controller.CampusMap;
import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.MatchResult;
import com.strawberryespresso.model.Message;
import com.strawberryespresso.model.Payment;
import com.strawberryespresso.model.PlannerSchedule;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.User;

import java.util.Scanner;

/**
 * Scanner text menu covering every role flow of Campus Errand Hub.
 * All processing goes through the ErrandHubService facade; every custom
 * exception is caught per action so the program never crashes.
 */
public class ConsoleMenu {

    private final ErrandHubService hub;
    private final Scanner in = new Scanner(System.in);
    private User currentUser; // null until login/register succeeds

    public ConsoleMenu(ErrandHubService hub) {
        this.hub = hub;
    }

    /** Main loop: pre-login menu, then the role menu of the logged-in user. */
    public void run() {
        while (true) {
            if (currentUser == null) {
                if (!preLoginMenu()) {
                    return; // user chose exit
                }
            } else if (currentUser.isRunnerRoleActive()) {
                runnerMenu();
            } else {
                requesterMenu();
            }
        }
    }

    /** Returns false when the user chooses to exit the program. */
    private boolean preLoginMenu() {
        System.out.println();
        System.out.println("--- Welcome to Campus Errand Hub ---");
        System.out.println("1. Login");
        System.out.println("2. Register");
        System.out.println("0. Exit");
        int choice = readInt("Choose: ");
        switch (choice) {
            case 1 -> doLogin();
            case 2 -> doRegister();
            case 0 -> {
                System.out.println("Goodbye! Data saved to data/*.txt.");
                return false;
            }
            default -> System.out.println("Unknown option.");
        }
        return true;
    }

    /** Prompts for credentials; a null return from the facade means wrong credentials. */
    private void doLogin() {
        System.out.print("User ID: ");
        String userId = in.nextLine().trim();
        System.out.print("Password: ");
        String password = in.nextLine().trim();
        User user = hub.login(userId, password);
        if (user == null) {
            System.out.println("Login failed: unknown user ID or wrong password.");
        } else {
            currentUser = user;
            System.out.println("Welcome back, " + user.getName() + ". " + user.getDashboardSummary());
        }
    }

    /** Registration form; base location must be one of the campus landmarks. */
    private void doRegister() {
        try {
            System.out.print("User ID: ");
            String userId = in.nextLine().trim();
            System.out.print("Name: ");
            String name = in.nextLine().trim();
            System.out.print("Password (6+ characters): ");
            String password = in.nextLine().trim();
            System.out.println("Start as (1) Requester or (2) Runner?");
            boolean asRunner = readInt("Choose: ") == 2;
            User user = hub.register(userId, name, password, asRunner);
            currentUser = user;
            System.out.println("Registered and logged in. " + user.getDashboardSummary());
        } catch (InvalidInputException ex) {
            System.out.println("[InvalidInputException] " + ex.getMessage());
        }
    }

    /** Menu shown while the logged-in account is in Requester mode. */
    private void requesterMenu() {
        System.out.println();
        System.out.println("--- Requester: " + currentUser.getName() + " ---");
        System.out.println("1. Post a new errand");
        System.out.println("2. Chat with a runner about an errand");
        System.out.println("3. Record payment for a completed errand");
        System.out.println("4. Mark payment as paid");
        System.out.println("5. Rate a runner");
        System.out.println("6. Cancel an errand");
        System.out.println("7. View my posted errands");
        System.out.println("8. Switch to Runner role");
        System.out.println("0. Log out");
        int choice = readInt("Choose: ");
        switch (choice) {
            case 1 -> doPostErrand();
            case 2 -> doChat(true);
            case 3 -> doRecordPayment();
            case 4 -> doMarkPaid();
            case 5 -> doRate();
            case 6 -> doCancelErrand();
            case 7 -> listErrands(hub.myPostedErrands(currentUser.getUserId()));
            case 8 -> doSwitchRole();
            case 0 -> currentUser = null;
            default -> System.out.println("Unknown option.");
        }
    }

    /** Menu shown while the logged-in account is in Runner mode. */
    private void runnerMenu() {
        System.out.println();
        System.out.println("--- Runner: " + currentUser.getName() + " ---");
        System.out.println("1. Search open errands (filters)");
        System.out.println("2. Accept an errand");
        System.out.println("3. Recommended errands (AI smart matching)");
        System.out.println("4. Plan my day (AI route planner)");
        System.out.println("5. Complete an errand");
        System.out.println("6. View my assigned errands");
        System.out.println("7. Chat with a requester about an errand");
        System.out.println("8. View my earnings");
        System.out.println("9. Weekly performance report (AI)");
        System.out.println("10. View latest report");
        System.out.println("11. Switch to Requester role");
        System.out.println("0. Log out");
        int choice = readInt("Choose: ");
        switch (choice) {
            case 1 -> doSearch();
            case 2 -> doAccept();
            case 3 -> doRecommend();
            case 4 -> doPlan();
            case 5 -> doComplete();
            case 6 -> listErrands(hub.myAssignedErrands(currentUser.getUserId()));
            case 7 -> doChat(false);
            case 8 -> System.out.println("Total earnings: RM " + hub.myEarnings(currentUser.getUserId()));
            case 9 -> doWeeklyReport();
            case 10 -> doViewLatestReport();
            case 11 -> doSwitchRole();
            case 0 -> currentUser = null;
            default -> System.out.println("Unknown option.");
        }
    }

    /**
     * Generates (or re-serves, when nothing changed) the runner's weekly
     * performance report and prints it: scorecard, AI narrative + tips,
     * category totals and the saved file paths (txt + html twin).
     */
    private void doWeeklyReport() {
        try {
            System.out.println("Generating your weekly report (AI)...");
            com.strawberryespresso.model.WeeklyReport r =
                    hub.generateWeeklyReport(currentUser.getUserId());
            if (r.isUnchanged()) {
                System.out.println();
                System.out.println("No changes since your last report - showing it as-is "
                        + "(no AI re-run).");
            }
            System.out.println();
            System.out.println("=== Weekly report: " + r.getWeekStart() + " to "
                    + r.getWeekEnd() + "  ["
                    + (r.isUnchanged() ? "unchanged" : r.isRefreshed() ? "refreshed" : "new") + "]");
            System.out.println("Earnings paid: "
                    + com.strawberryespresso.model.WeeklyReport.money(r.getEarnings()));
            System.out.println("Awaiting payment: "
                    + com.strawberryespresso.model.WeeklyReport.money(r.getPendingAmount()));
            System.out.println("Errands completed: " + r.getCompletedCount());
            if (r.getRatingCount() > 0) {
                System.out.printf("Average rating: %.1f/5 from %d rating(s)%n",
                        r.getAvgRating(), r.getRatingCount());
            }
            System.out.println();
            System.out.println("AI summary" + (r.isAiUsed() ? "" : " [offline mode]"));
            System.out.println("  " + r.getNarrative());
            System.out.println();
            System.out.println("Coaching tips" + (r.isAiUsed() ? "" : " [offline mode]"));
            for (int i = 0; i < r.getTips().length; i++) {
                System.out.println("  " + (i + 1) + ". " + r.getTips()[i]);
            }
            System.out.println();
            System.out.println("Earnings by category:");
            if (r.getCategoryCount() == 0) {
                System.out.println("  (none this week)");
            }
            for (int c = 0; c < r.getCategoryCount(); c++) {
                System.out.println("  " + r.getCategories()[c] + ": "
                        + com.strawberryespresso.model.WeeklyReport.money(r.getCategoryAmounts()[c])
                        + " (" + r.getCategoryCounts()[c] + ")");
            }
            System.out.println();
            System.out.println("Saved: reports/report_" + r.getRunnerId() + "_"
                    + r.getWeekStart() + ".txt (+ .html)");
        } catch (BusinessRuleException ex) {
            System.out.println("[BusinessRuleException] " + ex.getMessage());
        }
    }

    /**
     * Prints the runner's stored latest report without generating or
     * calling the AI - for when they just want to look at it again.
     */
    private void doViewLatestReport() {
        try {
            if (!hub.hasLatestReport(currentUser.getUserId())) {
                System.out.println("No report yet - generate one first (option 9).");
                return;
            }
            System.out.println("Stored report for week " + hub.latestReportWeek(currentUser.getUserId())
                    + ":");
            com.strawberryespresso.model.WeeklyReport r =
                    hub.loadLatestReport(currentUser.getUserId());
            printReportSummary(r);
        } catch (BusinessRuleException ex) {
            System.out.println("[BusinessRuleException] " + ex.getMessage());
        }
    }

    /** Shared scorecard + AI text + category printout for both report paths. */
    private void printReportSummary(com.strawberryespresso.model.WeeklyReport r) {
        System.out.println("=== Weekly report: " + r.getWeekStart() + " to "
                + r.getWeekEnd() + "  ["
                + (r.isUnchanged() ? "unchanged" : r.isRefreshed() ? "refreshed" : "new") + "]");
        System.out.println("Earnings paid: "
                + com.strawberryespresso.model.WeeklyReport.money(r.getEarnings()));
        System.out.println("Awaiting payment: "
                + com.strawberryespresso.model.WeeklyReport.money(r.getPendingAmount()));
        System.out.println("Errands completed: " + r.getCompletedCount());
        if (r.getRatingCount() > 0) {
            System.out.printf("Average rating: %.1f/5 from %d rating(s)%n",
                    r.getAvgRating(), r.getRatingCount());
        }
        System.out.println();
        System.out.println("AI summary" + (r.isAiUsed() ? "" : " [offline mode]"));
        System.out.println("  " + r.getNarrative());
        System.out.println();
        System.out.println("Coaching tips" + (r.isAiUsed() ? "" : " [offline mode]"));
        for (int i = 0; i < r.getTips().length; i++) {
            System.out.println("  " + (i + 1) + ". " + r.getTips()[i]);
        }
        System.out.println();
        System.out.println("Earnings by category:");
        if (r.getCategoryCount() == 0) {
            System.out.println("  (none this week)");
        }
        for (int c = 0; c < r.getCategoryCount(); c++) {
            System.out.println("  " + r.getCategories()[c] + ": "
                    + com.strawberryespresso.model.WeeklyReport.money(r.getCategoryAmounts()[c])
                    + " (" + r.getCategoryCounts()[c] + ")");
        }
        System.out.println();
        System.out.println("Saved: reports/report_" + r.getRunnerId() + "_"
                + r.getWeekStart() + ".txt (+ .html)");
    }

    /** Creates an errand from form input; validation errors are caught, not thrown. */
    private void doPostErrand() {
        try {
            System.out.print("Category (e.g. Parcel pickup, Food pickup, Grocery): ");
            String category = in.nextLine().trim();
            System.out.print("Description: ");
            String description = in.nextLine().trim();
            String pickup = pickLandmark("Pickup location");
            String dropoff = pickDropoffLandmark("Drop-off location");
            System.out.print("Deadline (yyyy-MM-dd HH:mm): ");
            String deadline = in.nextLine().trim();
            System.out.print("Offered payment (RM 1-500): ");
            double payment = Double.parseDouble(in.nextLine().trim());
            boolean urgent = readInt("Urgent (1) yes / (0) no: ") == 1;
            Errand e = hub.createErrand(currentUser.getUserId(), category, description,
                    pickup, dropoff, deadline, payment, urgent);
            System.out.println("Posted " + e.getErrandId() + (urgent ? " [URGENT]" : "")
                    + ". Check recommendations next.");
        } catch (InvalidInputException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        } catch (NumberFormatException ex) {
            System.out.println("[InvalidInputException] Payment must be a number, e.g. 4.50");
        }
    }

    /** Shared prompt: how the runner travels around campus (1-3, Enter = keep). */
    private void promptTravelMode() {
        String[] modes = hub.getTravelModes();
        System.out.println("Travel mode (affects travel times, scores and plans):");
        for (int i = 0; i < modes.length; i++) {
            System.out.println("  " + (i + 1) + ". " + modes[i]
                    + (modes[i].equals(hub.getTravelMode()) ? "  (current)" : ""));
        }
        System.out.print("Choice (Enter keeps current): ");
        String choice = in.nextLine().trim();
        if (choice.isEmpty()) return;
        try {
            int idx = Integer.parseInt(choice);
            if (idx >= 1 && idx <= modes.length) {
                hub.setTravelMode(modes[idx - 1]);
                System.out.println("Travel mode: " + hub.getTravelMode());
            } else {
                System.out.println("Keeping " + hub.getTravelMode() + ".");
            }
        } catch (NumberFormatException | InvalidInputException ex) {
            System.out.println("Keeping " + hub.getTravelMode() + ".");
        }
    }

    /** Runs the route planner on the runner's accepted (not yet completed) jobs. */
    private void doPlan() {
        promptTravelMode();
        PlannerSchedule plan = hub.planMyRunJobs(currentUser.getUserId());
        if (plan.getErrandCount() == 0) {
            System.out.println("No active jobs to plan. Accept an errand first.");
            return;
        }
        System.out.println("Starting from " + plan.getOrigin()
                + (plan.getOriginNote().isEmpty() ? "" : " - " + plan.getOriginNote())
                + ", by " + hub.getTravelMode().toLowerCase());
        System.out.println("AI mode: " + (plan.isAiUsed()
                ? "ONLINE" : "FALLBACK (ordered by deadline)"));

        System.out.println("Instructions:");
        String[] instructions = plan.getInstructions();
        for (int s = 0; s < instructions.length; s++) {
            System.out.println("  " + (s + 1) + ". " + instructions[s]);
        }

        System.out.println("Plan detail (cross-checked by backend):");
        int[] assignment = plan.getActionAssignment();
        Errand[] myJobs = null;
        for (int i = 0; i < plan.getErrandCount(); i++) {
            if (i == 0 || assignment[i] != assignment[i - 1]) {
                System.out.println("  Action " + (assignment[i] + 1) + ":");
            }
            String conflict = plan.getConflictFlags()[i];
            System.out.println("    " + (i + 1) + ". " + plan.getOrderedErrandIds()[i]
                    + "  (~" + PlannerSchedule.durationText(plan.getEstimatedMinutes()[i])
                    + ", done by ~" + PlannerSchedule.clockText(plan.getFinishMinutes()[i]) + ")"
                    + (conflict == null ? "" : "\n    [!] " + conflict));
            if (i + 1 < plan.getErrandCount() && assignment[i + 1] != assignment[i]) {
                System.out.println("    -> ~" + PlannerSchedule.durationText(
                        plan.getTravelLegMinutes()[i + 1]) + " "
                        + hub.getTravelMode().toLowerCase() + " to next pickup");
            }
        }
        if (plan.getConflictCount() == 0) {
            System.out.println("No deadline conflicts detected.");
        }
    }

    /** Shows ranked runners with score and explanation for one errand. */
    /** "Recommended errands": ranks open errands for the logged-in runner
     *  (deterministic score; AI rewrites the explanations). */
    private void doRecommend() {
        promptTravelMode();
        try {
            MatchResult[] ranked = hub.recommendErrands(currentUser.getUserId());
            System.out.println(hub.getLastOriginNote()
                    + " Ranked from " + hub.getLastOrigin() + " by "
                    + hub.getTravelMode().toLowerCase() + ". Top "
                    + ranked.length + " recommendations:");
            if (ranked.length == 0) {
                System.out.println("No open errands match right now.");
                return;
            }
            for (int i = 0; i < ranked.length; i++) {
                System.out.println((i + 1) + ". " + ranked[i].getErrand().getErrandId()
                        + "  RM " + String.format("%.2f", ranked[i].getErrand().getPayment())
                        + "  score " + String.format("%.0f/100", ranked[i].getScore()));
                System.out.println("   " + ranked[i].getExplanation());
            }
        } catch (BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    private void doRecordPayment() {
        try {
            System.out.print("Errand ID: ");
            Payment p = hub.recordPayment(currentUser.getUserId(), in.nextLine().trim());
            System.out.println("Payment recorded: RM " + p.getAmount() + " (" + p.getStatus() + ")");
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    private void doMarkPaid() {
        try {
            System.out.print("Errand ID: ");
            Payment p = hub.markPaid(currentUser.getUserId(), in.nextLine().trim());
            System.out.println("Payment marked Paid: RM " + p.getAmount());
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    private void doRate() {
        try {
            System.out.print("Errand ID: ");
            String errandId = in.nextLine().trim();
            int stars = readInt("Stars (1-5): ");
            System.out.print("Comment: ");
            String comment = in.nextLine().trim();
            Rating r = hub.rateRunner(currentUser.getUserId(), errandId, stars, comment);
            System.out.println("Rated " + r.getStars() + " stars. Thanks!");
        } catch (InvalidInputException | ErrandNotFoundException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    /** Requester cancels an errand: allowed while Pending or Accepted,
     *  never once completed (payment due) or already cancelled. */
    private void doCancelErrand() {
        try {
            System.out.print("Errand ID to cancel: ");
            hub.cancelErrand(currentUser.getUserId(), in.nextLine().trim());
            System.out.println("Errand cancelled.");
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    private void doAccept() {
        try {
            System.out.print("Errand ID to accept: ");
            hub.acceptErrand(currentUser.getUserId(), in.nextLine().trim());
            System.out.println("Accepted! You can complete it when done.");
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    private void doComplete() {
        try {
            System.out.print("Errand ID to complete: ");
            hub.completeErrand(currentUser.getUserId(), in.nextLine().trim());
            System.out.println("Errand completed. The requester can now pay and rate.");
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    /** Switches the account role via the facade's polymorphic swap. */
    private void doSwitchRole() {
        try {
            currentUser = hub.switchRole(currentUser.getUserId());
            System.out.println("Switched. " + currentUser.getDashboardSummary());
        } catch (BusinessRuleException ex) {
            System.out.println("[BusinessRuleException] " + ex.getMessage());
        }
    }

    /** Smart search: filters open errands (blank/0 = no filter on that axis). */
    private void doSearch() {
        System.out.print("Keyword (blank = any): ");
        String keyword = in.nextLine().trim();
        System.out.print("Min payment RM (blank = any): ");
        String minRaw = in.nextLine().trim();
        System.out.print("Max payment RM (blank = any): ");
        String maxRaw = in.nextLine().trim();
        String[] landmarks = CampusMap.getLandmarks();
        System.out.println("Pickup location: 0 = any");
        for (int i = 0; i < landmarks.length; i++) {
            System.out.println("  " + (i + 1) + ". " + landmarks[i]);
        }
        int pick = readInt("Number: ");
        String pickup = (pick >= 1 && pick <= landmarks.length) ? landmarks[pick - 1] : null;
        boolean urgentOnly = readInt("Urgent only (1) yes / (0) no: ") == 1;

        double min = 0, max = 0;
        try {
            if (!minRaw.isEmpty()) min = Double.parseDouble(minRaw);
        } catch (NumberFormatException ex) {
            System.out.println("Min payment ignored - not a number.");
        }
        try {
            if (!maxRaw.isEmpty()) max = Double.parseDouble(maxRaw);
        } catch (NumberFormatException ex) {
            System.out.println("Max payment ignored - not a number.");
        }

        Errand[] results = hub.searchErrands(keyword, min, max, pickup, urgentOnly,
                currentUser.getUserId());
        if (results.length == 0) {
            System.out.println("Nothing matches those filters. Clear them and try again.");
            return;
        }
        listErrands(results);
    }

    /** Chat: shows the errand's thread, then sends until the user enters blank. */
    private void doChat(boolean asRequester) {
        System.out.print("Errand ID: ");
        String errandId = in.nextLine().trim();
        try {
            Message[] thread = asRequester
                    ? hub.messagesFor(errandId, currentUser.getUserId())
                    : hub.messagesForRunner(errandId, currentUser.getUserId());
            if (thread.length == 0) {
                System.out.println("No messages yet - start the conversation.");
            } else {
                for (int i = 0; i < thread.length; i++) {
                    Message m = thread[i];
                    String who = m.getSenderId().equals(currentUser.getUserId()) ? "You" : m.getSenderId();
                    System.out.println("[" + m.getTimestamp() + "] " + who + ": " + m.getText());
                }
            }
            System.out.println("Type a message to send (blank = stop): ");
            while (true) {
                System.out.print("> ");
                String text = in.nextLine().trim();
                if (text.isEmpty()) return;
                try {
                    hub.sendMessage(currentUser.getUserId(), errandId, text);
                    System.out.println("Sent.");
                } catch (InvalidInputException | ErrandNotFoundException | BusinessRuleException ex) {
                    System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
                    return;
                }
            }
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    /** Lists errands in a compact table; friendly message when empty. */
    private void listErrands(Errand[] errands) {
        if (errands.length == 0) {
            System.out.println("(no errands to show)");
            return;
        }
        for (int i = 0; i < errands.length; i++) {
            Errand e = errands[i];
            System.out.println(e.getErrandId() + " [" + e.getStatus() + "]"
                    + (e.isUrgent() ? " [URGENT]" : "") + " " + e.getCategory()
                    + " - " + e.getDescription());
            System.out.println("    " + (e.isOnSite()
                    ? e.getPickupLocation() + " (on-site)"
                    : e.getPickupLocation() + " > " + e.getDropoffLocation())
                    + "  by " + e.getDeadline() + "  RM " + e.getPayment()
                    + (e.getRunnerId() == null || e.getRunnerId().isEmpty() ? "" : "  runner: " + e.getRunnerId()));
        }
    }

    /**
     * Lets the user pick one of the 10 campus landmarks by number, so the
     * location is always valid before reaching the facade.
     */
    private String pickLandmark(String label) {
        String[] landmarks = CampusMap.getLandmarks();
        System.out.println(label + ":");
        for (int i = 0; i < landmarks.length; i++) {
            System.out.println("  " + (i + 1) + ". " + landmarks[i]);
        }
        int pick = readInt("Number: ");
        if (pick < 1 || pick > landmarks.length) {
            return "?"; // let the facade raise InvalidInputException with its message
        }
        return landmarks[pick - 1];
    }

    /**
     * Drop-off picker: option 0 means the errand is done entirely at the
     * pickup location (parcel collection, queuing) - no delivery leg.
     */
    private String pickDropoffLandmark(String label) {
        String[] landmarks = CampusMap.getLandmarks();
        System.out.println(label + " (0 = same as pickup / on-site):");
        for (int i = 0; i < landmarks.length; i++) {
            System.out.println("  " + (i + 1) + ". " + landmarks[i]);
        }
        int pick = readInt("Number: ");
        if (pick == 0) {
            return com.strawberryespresso.model.Errand.DROP_OFF_SAME;
        }
        if (pick < 1 || pick > landmarks.length) {
            return "?"; // let the facade raise InvalidInputException with its message
        }
        return landmarks[pick - 1];
    }

    /** Reads a whole line and parses it as int; re-prompts on bad input. */
    private int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            String line = in.nextLine().trim();
            try {
                return Integer.parseInt(line);
            } catch (NumberFormatException ex) {
                System.out.println("Please enter a number.");
            }
        }
    }
}
