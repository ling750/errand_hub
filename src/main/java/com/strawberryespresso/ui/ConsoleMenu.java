package com.strawberryespresso.ui;

import com.strawberryespresso.controller.CampusMap;
import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.MatchResult;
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
            String baseLocation = pickLandmark("Your base location");
            User user = hub.register(userId, name, password, asRunner, baseLocation);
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
        System.out.println("2. Plan my errands (AI Planner)");
        System.out.println("3. View recommended runners for an errand");
        System.out.println("4. Confirm a runner's acceptance");
        System.out.println("5. Record payment for a completed errand");
        System.out.println("6. Mark payment as paid");
        System.out.println("7. Rate a runner");
        System.out.println("8. View my posted errands");
        System.out.println("9. Switch to Runner role");
        System.out.println("0. Log out");
        int choice = readInt("Choose: ");
        switch (choice) {
            case 1 -> doPostErrand();
            case 2 -> doPlan();
            case 3 -> doRecommend();
            case 4 -> doConfirmAcceptance();
            case 5 -> doRecordPayment();
            case 6 -> doMarkPaid();
            case 7 -> doRate();
            case 8 -> listErrands(hub.myPostedErrands(currentUser.getUserId()));
            case 9 -> doSwitchRole();
            case 0 -> currentUser = null;
            default -> System.out.println("Unknown option.");
        }
    }

    /** Menu shown while the logged-in account is in Runner mode. */
    private void runnerMenu() {
        System.out.println();
        System.out.println("--- Runner: " + currentUser.getName() + " ---");
        System.out.println("1. Browse open errands");
        System.out.println("2. Accept an errand");
        System.out.println("3. Start an errand");
        System.out.println("4. Complete an errand");
        System.out.println("5. View my assigned errands");
        System.out.println("6. View my earnings");
        System.out.println("7. Toggle availability");
        System.out.println("8. Switch to Requester role");
        System.out.println("0. Log out");
        int choice = readInt("Choose: ");
        switch (choice) {
            case 1 -> listErrands(hub.browseOpenErrands());
            case 2 -> doAccept();
            case 3 -> doStart();
            case 4 -> doComplete();
            case 5 -> listErrands(hub.myAssignedErrands(currentUser.getUserId()));
            case 6 -> System.out.println("Total earnings: RM " + hub.myEarnings(currentUser.getUserId()));
            case 7 -> {
                boolean available = readInt("Set availability (1) available / (0) unavailable: ") == 1;
                hub.setAvailability(currentUser.getUserId(), available);
                System.out.println(available ? "You are now AVAILABLE for errands." : "You are now UNAVAILABLE.");
            }
            case 8 -> doSwitchRole();
            case 0 -> currentUser = null;
            default -> System.out.println("Unknown option.");
        }
    }

    /** Creates an errand from form input; validation errors are caught, not thrown. */
    private void doPostErrand() {
        try {
            System.out.print("Category (e.g. Parcel pickup, Food pickup, Grocery): ");
            String category = in.nextLine().trim();
            System.out.print("Description: ");
            String description = in.nextLine().trim();
            String pickup = pickLandmark("Pickup location");
            String dropoff = pickLandmark("Drop-off location");
            System.out.print("Deadline (yyyy-MM-dd HH:mm): ");
            String deadline = in.nextLine().trim();
            System.out.print("Offered payment (RM 0-500): ");
            double payment = Double.parseDouble(in.nextLine().trim());
            Errand e = hub.createErrand(currentUser.getUserId(), category, description,
                    pickup, dropoff, deadline, payment);
            System.out.println("Posted " + e.getErrandId() + ". Run the Planner or check recommendations next.");
        } catch (InvalidInputException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        } catch (NumberFormatException ex) {
            System.out.println("[InvalidInputException] Payment must be a number, e.g. 4.50");
        }
    }

    /** Runs the Intelligent Errand Planner on the requester's open errands. */
    private void doPlan() {
        PlannerSchedule plan = hub.planMyErrands(currentUser.getUserId());
        if (plan.getErrandCount() == 0) {
            System.out.println("No open errands to plan. Post an errand first.");
            return;
        }
        System.out.println("AI mode: " + (hub.isAiAvailable() ? "ONLINE" : "FALLBACK (ordered by deadline)"));
        if (plan.getAiSummary() != null) {
            System.out.println("AI reasoning: " + plan.getAiSummary());
        }
        System.out.println("Recommended order (cross-checked by backend):");
        for (int i = 0; i < plan.getErrandCount(); i++) {
            System.out.println("    " + (i + 1) + ". " + plan.getOrderedErrandIds()[i]
                    + "  (~" + String.format("%.1f", plan.getEstimatedHours()[i]) + " h)");
        }
        for (int i = 0; i < plan.getConflictCount(); i++) {
            System.out.println("    [!] " + plan.getConflictFlags()[i]);
        }
        if (plan.getConflictCount() == 0) {
            System.out.println("No deadline conflicts detected.");
        }
    }

    /** Shows ranked runners with score and explanation for one errand. */
    private void doRecommend() {
        try {
            System.out.print("Errand ID (e.g. E001): ");
            String errandId = in.nextLine().trim();
            MatchResult[] ranked = hub.recommendRunners(errandId);
            if (ranked.length == 0) {
                System.out.println("No available runners right now.");
                return;
            }
            for (int i = 0; i < ranked.length; i++) {
                System.out.println((i + 1) + ". " + ranked[i].getRunner().getName()
                        + " (" + ranked[i].getRunner().getUserId() + ")"
                        + "  score " + String.format("%.0f/100", ranked[i].getScore()));
                System.out.println("   " + ranked[i].getExplanation());
            }
        } catch (ErrandNotFoundException ex) {
            System.out.println("[ErrandNotFoundException] " + ex.getMessage());
        }
    }

    private void doConfirmAcceptance() {
        try {
            System.out.print("Errand ID to confirm: ");
            hub.confirmAcceptance(currentUser.getUserId(), in.nextLine().trim());
            System.out.println("Acceptance confirmed. The runner can now start the errand.");
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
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

    private void doAccept() {
        try {
            System.out.print("Errand ID to accept: ");
            hub.acceptErrand(currentUser.getUserId(), in.nextLine().trim());
            System.out.println("Accepted! Waiting for the requester to confirm.");
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
            System.out.println("[" + ex.getClass().getSimpleName() + "] " + ex.getMessage());
        }
    }

    private void doStart() {
        try {
            System.out.print("Errand ID to start: ");
            hub.startErrand(currentUser.getUserId(), in.nextLine().trim());
            System.out.println("Errand started. Complete it when done.");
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

    /** Lists errands in a compact table; friendly message when empty. */
    private void listErrands(Errand[] errands) {
        if (errands.length == 0) {
            System.out.println("(no errands to show)");
            return;
        }
        for (int i = 0; i < errands.length; i++) {
            Errand e = errands[i];
            System.out.println(e.getErrandId() + " [" + e.getStatus() + "] " + e.getCategory()
                    + " - " + e.getDescription());
            System.out.println("    " + e.getPickupLocation() + " > " + e.getDropoffLocation()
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
