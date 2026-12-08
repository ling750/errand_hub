package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.gui.RunnerDashboard;
import com.strawberryespresso.model.User;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;

/**
 * Smoke test for the travel-mode frontend (2026-12-08): the Recommended
 * errands screen renders a travel-mode picker (Walking/Cycling/Driving)
 * in the location row, picking Cycling re-ranks and updates the facade
 * mode, and the label mentions the mode. Run with the openjfx module path.
 */
public class ModeFrontendTest extends Application {

    private int failures = 0;
    private Stage stage;

    private void check(boolean ok, String name) {
        System.out.println((ok ? "PASS " : "FAIL ") + name);
        if (!ok) failures++;
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        ErrandHubService hub = new ErrandHubService();
        String css = getClass().getResource("/errandhub.css").toExternalForm();

        User elin = hub.login("elin", "pass123");
        check(elin != null, "elin logs in");
        if (elin != null && !elin.isRunnerRoleActive()) {
            try {
                hub.switchRole(elin.getUserId());
            } catch (Exception ex) {
                check(false, "switch elin to runner (" + ex + ")");
            }
            elin = hub.login("elin", "pass123");
        }
        final ErrandHubService finalHub = hub;

        try {
            RunnerDashboard rn = new RunnerDashboard(new StubApp(), hub, elin);
            Scene scene = new Scene(rn.getRoot(), 900, 600);
            scene.getStylesheets().add(css);
            stage.setScene(scene);
            stage.show();
            applyCss(scene);

            Button recommend = findButton(scene.getRoot(), "Recommended errands");
            check(recommend != null, "recommend sidebar item exists");
            if (recommend != null) recommend.fire();

            // background task (location + AI): poll for the location row
            awaitCondition(scene, 90000, this::locationRowPresent, row -> {
                check(row != null, "location row appears");
                String text = row == null ? "" : nodeText(row);
                check(text.contains("by walking"), "row shows current mode");

                MenuButton mode = findModePicker(scene.getRoot());
                check(mode != null, "travel-mode picker present");
                if (mode != null) {
                    check(mode.getText() != null && mode.getText().contains("Walking"),
                            "picker shows current mode");
                    MenuItem cycling = findItem(mode, "Cycling");
                    check(cycling != null, "Cycling option exists");
                    if (cycling != null) {
                        cycling.fire();
                        // re-rank runs in the background; poll until the row
                        // comes back with the new mode
                        awaitModeRow(scene, 90000, "by cycling", done -> {
                            check(done, "re-ranked row shows by cycling");
                            check("Cycling".equals(finalHub.getTravelMode()),
                                    "facade mode updated to Cycling");
                            finish();
                        });
                        return;
                    }
                }
                finish();
            });
        } catch (Exception ex) {
            check(false, "runner recommend screen (" + ex + ")");
            finish();
        }
    }

    private void finish() {
        System.out.println(failures == 0 ? "ALL PASS" : failures + " FAILURES");
        Platform.exit();
        System.exit(failures == 0 ? 0 : 1);
    }

    // ---- polling helpers (self-repeating PauseTransition, FX thread safe) ----

    private void awaitCondition(Scene scene, long timeoutMs,
                                java.util.function.Predicate<Scene> condition,
                                java.util.function.Consumer<HBox> onDone) {
        final long deadline = System.currentTimeMillis() + timeoutMs;
        final javafx.animation.PauseTransition tick = new javafx.animation.PauseTransition(
                javafx.util.Duration.millis(300));
        tick.setOnFinished(ev -> {
            if (condition.test(scene)) {
                onDone.accept(findLocationRow(scene.getRoot()));
            } else if (System.currentTimeMillis() >= deadline) {
                onDone.accept(null);
            } else {
                tick.playFromStart();
            }
        });
        tick.play();
    }

    private void awaitModeRow(Scene scene, long timeoutMs, String marker,
                              java.util.function.Consumer<Boolean> onDone) {
        final long deadline = System.currentTimeMillis() + timeoutMs;
        final javafx.animation.PauseTransition tick = new javafx.animation.PauseTransition(
                javafx.util.Duration.millis(300));
        tick.setOnFinished(ev -> {
            HBox row = findLocationRow(scene.getRoot());
            if (row != null && nodeText(row).contains(marker)) {
                onDone.accept(true);
            } else if (System.currentTimeMillis() >= deadline) {
                onDone.accept(false);
            } else {
                tick.playFromStart();
            }
        });
        tick.play();
    }

    private boolean locationRowPresent(Scene scene) {
        return findLocationRow(scene.getRoot()) != null;
    }

    private HBox findLocationRow(Node node) {
        if (node instanceof HBox) {
            HBox box = (HBox) node;
            if (nodeText(box).contains("Ranked from")) return box;
        }
        for (Node child : childrenOf(node)) {
            HBox found = findLocationRow(child);
            if (found != null) return found;
        }
        return null;
    }

    private MenuButton findModePicker(Node node) {
        if (node instanceof MenuButton) {
            MenuButton mb = (MenuButton) node;
            if (mb.getAccessibleText() != null
                    && mb.getAccessibleText().contains("travel")) return mb;
        }
        for (Node child : childrenOf(node)) {
            MenuButton found = findModePicker(child);
            if (found != null) return found;
        }
        return null;
    }

    private MenuItem findItem(MenuButton button, String text) {
        for (MenuItem item : button.getItems()) {
            if (text.equals(item.getText())) return item;
        }
        return null;
    }

    private Button findButton(Node node, String text) {
        if (node instanceof Button && text.equals(((Button) node).getText())) {
            return (Button) node;
        }
        for (Node child : childrenOf(node)) {
            Button found = findButton(child, text);
            if (found != null) return found;
        }
        return null;
    }

    private String nodeText(Node node) {
        StringBuilder sb = new StringBuilder();
        collectText(node, sb);
        return sb.toString();
    }

    private void collectText(Node node, StringBuilder sb) {
        if (node instanceof javafx.scene.control.Labeled) {
            sb.append(((javafx.scene.control.Labeled) node).getText()).append(' ');
        }
        for (Node child : childrenOf(node)) {
            collectText(child, sb);
        }
    }

    private java.util.List<Node> childrenOf(Node node) {
        java.util.List<Node> out = new java.util.ArrayList<>();
        if (node instanceof javafx.scene.Parent) {
            out.addAll(((javafx.scene.Parent) node).getChildrenUnmodifiable());
        }
        return out;
    }

    private void applyCss(Scene scene) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    /** Stub app: log out must not touch the real app shell from a harness. */
    private static final class StubApp extends com.strawberryespresso.gui.ErrandHubApp {
        @Override
        public void showLogin() { /* no-op in harness */ }
    }

    public static void main(String[] args) { launch(args); }
}
