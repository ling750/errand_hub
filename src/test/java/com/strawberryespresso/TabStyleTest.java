package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.gui.ErrandHubApp;
import com.strawberryespresso.gui.RequesterDashboard;
import com.strawberryespresso.model.User;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/**
 * Verifies the flat text-tab style: pill styling gone (no rounded
 * background), active tab carries an underline, and switching tabs
 * never changes a tab's size (the 3px underline space is reserved).
 */
public class TabStyleTest extends Application {

    private int failures = 0;

    @Override
    public void start(Stage stage) {
        ErrandHubService hub = new ErrandHubService();
        User huiling = hub.login("huiling", "pass123");
        RequesterDashboard rq = new RequesterDashboard(new StubApp(), hub, huiling);
        Scene scene = new Scene(rq.getRoot(), 900, 600);
        scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
        scene.getRoot().applyCss();
        scene.getRoot().layout();

        Button firstTab = null;
        Button secondTab = null;
        for (javafx.scene.Node n : rq.getRoot().lookupAll(".status-tab")) {
            if (n instanceof Button b) {
                if (firstTab == null) {
                    firstTab = b;
                } else if (secondTab == null) {
                    secondTab = b;
                }
            }
        }
        check("tabs found", firstTab != null && secondTab != null);
        if (firstTab == null || secondTab == null) {
            finish();
            return;
        }

        // pill styling gone: background fill (if any) is fully transparent
        javafx.scene.layout.Region r1 = (Region) firstTab;
        boolean transparentBg = r1.getBackground() == null
                || r1.getBackground().getFills().isEmpty()
                || r1.getBackground().getFills().stream()
                        .allMatch(f -> f.getFill() instanceof javafx.scene.paint.Color c
                                && c.getOpacity() == 0);
        check("no pill background (transparent)", transparentBg);
        check("active underline present",
                firstTab.getBorder() != null
                        && !firstTab.getBorder().getStrokes().isEmpty()
                        && firstTab.getBorder().getStrokes().get(0).getWidths().getBottom() >= 2.5);
        check("inactive tab has no visible underline",
                isTransparentBottom(secondTab));

        // layout stability: switching tabs must not resize any tab
        double w1 = firstTab.getWidth();
        double h1 = firstTab.getHeight();
        double w2 = secondTab.getWidth();
        double h2 = secondTab.getHeight();
        secondTab.fire();
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        check("tab sizes stable after switch ("
                + (secondTab.getWidth() - w2) + "," + (secondTab.getHeight() - h2) + ")",
                firstTab.getWidth() == w1 && firstTab.getHeight() == h1
                        && secondTab.getWidth() == w2 && secondTab.getHeight() == h2);
        finish();
    }

    private boolean isTransparentBottom(Button b) {
        return b.getBorder() == null || b.getBorder().getStrokes().isEmpty()
                || javafx.scene.paint.Color.TRANSPARENT.equals(
                        b.getBorder().getStrokes().get(0).getBottomStroke());
    }

    private void finish() {
        System.out.println(failures == 0 ? "ALL PASS" : failures + " FAILURES");
        Platform.exit();
        System.exit(failures == 0 ? 0 : 1);
    }

    private void check(String name, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + name);
        if (!ok) {
            failures++;
        }
    }

    private static final class StubApp extends ErrandHubApp {
        @Override
        public void showDashboard(User user) { }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
