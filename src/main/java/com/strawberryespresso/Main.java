package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.gui.ErrandHubApp;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.ui.ConsoleMenu;

/**
 * Entry point for Campus Errand Hub (Track 5, Team Strawberry Espresso).
 * Launches the JavaFX GUI by default; pass the argument "console" to run
 * the Scanner text menu instead (course requirement #4, also used for
 * report screenshots). On a fresh install the seed data (sample users and
 * errands) is written once so both frontends open with demo content.
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("=========================================");
        System.out.println("  Campus Errand Hub - Team Strawberry Espresso");
        System.out.println("  Track 5: Business & Productivity");
        System.out.println("=========================================");

        ErrandHubService hub = new ErrandHubService();
        seedIfFresh(hub);
        System.out.println(hub.isAiAvailable()
                ? "AI: ONLINE (ilmu.ai reachable)"
                : "AI: OFFLINE - features fall back to deterministic mode");
        System.out.println("Cloud: " + hub.cloudStatus());

        if (args.length > 0 && args[0].equalsIgnoreCase("console")) {
            new ConsoleMenu(hub).run();
        } else {
            ErrandHubApp.launchGui(hub);
        }
    }

    /**
     * First run only: create the sample users and a few errands so the
     * GUI and console menu open with real demo content. huiling is the
     * main test account (requester); the other users' open errands give
     * runners something to browse and accept. Detected by the absence of
     * the seed requester's errands.
     */
    private static void seedIfFresh(ErrandHubService hub) {
        if (hub.myPostedErrands("huiling").length > 0) {
            return; // data/ already loaded from a previous run
        }
        try {
            hub.register("huiling", "Yeoh Hui Ling", "pass123", false);
            hub.register("yihan", "Leow Yi Han", "pass123", false);
            hub.register("elin", "Elin Lim", "pass123", true);
            hub.register("xinjun", "Cheng Xin Jun", "pass123", true);
            // huiling's errands: the planner/matching demo material
            hub.createErrand("huiling", "Parcel pickup",
                    "Collect parcel from UM post office", "UM Post Office", "KTDI",
                    "2026-12-20 17:00", 5.00);
            hub.createErrand("huiling", "Food pickup",
                    "Lunch box from Perdanasiswa cafeteria", "Perdanasiswa", "KTDI",
                    "2026-12-20 13:00", 4.00);
            // another user's errands: so the runner browse/accept flow has content
            hub.createErrand("yihan", "Printing",
                    "Print thesis chapter at DTC print shop", "DTC", "KTDI",
                    "2026-12-20 12:00", 3.00);
            hub.createErrand("yihan", "Grocery",
                    "Snacks from the Varsity Mall mini market", "Varsity Mall", "KTDI",
                    "2026-12-20 17:00", 6.00);
            // one accepted errand: huiling sees it accepted -> runner completes -> pay -> rate
            Errand lunch = hub.createErrand("huiling", "Food pickup",
                    "Bubble tea from Varsity Mall, deliver to KK11", "Varsity Mall", "KTDI",
                    "2026-12-20 16:00", 6.50);
            hub.acceptErrand("xinjun", lunch.getErrandId());
        } catch (InvalidInputException | BusinessRuleException | ErrandNotFoundException ex) {
            System.out.println("Seed data skipped: " + ex.getMessage());
        }
    }
}
