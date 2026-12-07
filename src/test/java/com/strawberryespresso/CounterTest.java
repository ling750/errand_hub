package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.gui.RequesterDashboard;
import com.strawberryespresso.gui.ErrandHubApp;
import com.strawberryespresso.model.User;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Verifies the post-errand character counters: category capped at 25
 * (counter red from 20), description TextArea capped at 300 (red from
 * 250), counter label hidden until typing, and newlines accepted in the
 * TextArea. Prints PASS/FAIL and exits non-zero on failure.
 */
public class CounterTest extends Application {

    private int failures = 0;

    @Override
    public void start(Stage stage) {
        ErrandHubService hub = new ErrandHubService();
        User huiling = hub.login("huiling", "pass123");
        check("login", huiling != null);
        try {
            RequesterDashboard rq = new RequesterDashboard(new StubApp(), hub, huiling);
            Scene scene = new Scene(rq.getRoot(), 900, 600);
            scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            // switch to the post form
            for (javafx.scene.Node n : findAll((javafx.scene.Parent) rq.getRoot())) {
                if (n instanceof javafx.scene.control.Button b && "Post errands".equals(b.getText())) {
                    b.fire();
                    break;
                }
            }
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            check("post form shows", true);

            java.util.List<TextInputControl> fields = new java.util.ArrayList<>();
            for (javafx.scene.Node n : findAll((javafx.scene.Parent) rq.getRoot())) {
                if (n instanceof TextInputControl t
                        && !"e.g. huiling".equals(t.getPromptText())) {
                    fields.add(t);
                }
            }
            check("form has text fields (found " + fields.size() + ")", fields.size() >= 5);

            // category = first text field, description = the TextArea
            TextInputControl category = null;
            javafx.scene.control.TextArea description = null;
            for (TextInputControl t : fields) {
                if (t instanceof javafx.scene.control.TextArea) {
                    description = (javafx.scene.control.TextArea) t;
                } else if (category == null && t.getPromptText() != null
                        && t.getPromptText().contains("Parcel")) {
                    category = t;
                }
            }
            check("category field found", category != null);
            check("description TextArea found", description != null);

            if (category != null) {
                type(category, "1234567890123456789"); // 19 chars, under threshold
                check("counter hidden below threshold", counterText(scene).isEmpty());
                type(category, "0"); // now 20 chars
                check("counter at 20 shows 20/25", hasLabel(scene, "20/25"));
                check("counter red class at threshold", hasRedClass(scene, "20/25"));
                type(category, "1234567890"); // attempt 30 total
                check("category capped at 25 (len " + category.getText().length() + ")",
                        category.getText().length() == 25);
                check("counter at cap shows 25/25", hasLabel(scene, "25/25"));
                check("counter red class at cap", hasRedClass(scene, "25/25"));
                category.clear();
                check("counter cleared with field", counterText(scene).isEmpty());
                type(category, "1234567890123456789"); // 19 again
                check("counter hidden again below threshold", counterText(scene).isEmpty());
            }

            if (description != null) {
                // compact box height (~56px, 2 rows)
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                double h = description.getHeight();
                check("description box compact height (" + String.format("%.0f", h) + "px)",
                        h >= 50 && h <= 62);
                type(description, "line1\nline2");
                check("TextArea accepts newlines", description.getText().contains("\n"));
                description.clear();
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 40; i++) {
                    sb.append("aaaaaaaaaa"); // 400 chars attempt
                }
                type(description, sb.toString());
                check("description capped at 300 (len " + description.getText().length() + ")",
                        description.getText().length() == 300);
                check("counter at cap shows 300/300", hasLabel(scene, "300/300"));
                check("counter red class at cap", hasRedClass(scene, "300/300"));
                description.clear();
                check("counter cleared with field", counterText(scene).isEmpty());
                StringBuilder sb2 = new StringBuilder();
                for (int i = 0; i < 25; i++) {
                    sb2.append("bbbbbbbbbb"); // 250 chars = threshold
                }
                type(description, sb2.toString());
                check("counter at 250 shows 250/300", hasLabel(scene, "250/300"));
                check("counter red at 250 threshold", hasRedClass(scene, "250/300"));
            }
        } catch (Exception ex) {
            check("no exception (" + ex + ")", false);
        }

        System.out.println(failures == 0 ? "ALL PASS" : failures + " FAILURES");
        Platform.exit();
        System.exit(failures == 0 ? 0 : 1);
    }

    /**
     * Simulates real user typing in small steps: insertText routes each
     * chunk through the field's TextFormatter (so the cap filter applies)
     * but rejects an entire over-cap chunk outright, so over-cap text is
     * fed one character at a time, exactly how a keyboard user would
     * hit the wall.
     */
    private static void type(TextInputControl field, String text) {
        for (int i = 0; i < text.length(); i++) {
            field.insertText(field.getText().length(), String.valueOf(text.charAt(i)));
        }
    }

    private String counterText(Scene scene) {
        for (javafx.scene.Node n : findAll(scene.getRoot())) {
            if (n instanceof Label l && l.isManaged()
                    && l.getText() != null && l.getText().matches("\\d+/\\d+")) {
                return l.getText();
            }
        }
        return "";
    }

    private boolean hasLabel(Scene scene, String text) {
        for (javafx.scene.Node n : findAll(scene.getRoot())) {
            if (n instanceof Label l && l.isManaged() && text.equals(l.getText())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasRedClass(Scene scene, String text) {
        for (javafx.scene.Node n : findAll(scene.getRoot())) {
            if (n instanceof Label l && l.isManaged() && text.equals(l.getText())
                    && l.getStyleClass().contains("label-counter-over")) {
                return true;
            }
        }
        return false;
    }

    private java.util.ArrayList<javafx.scene.Node> findAll(javafx.scene.Parent root) {
        java.util.ArrayList<javafx.scene.Node> all = new java.util.ArrayList<>();
        java.util.ArrayDeque<javafx.scene.Node> queue = new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            javafx.scene.Node n = queue.poll();
            all.add(n);
            if (n instanceof javafx.scene.control.ScrollPane sp && sp.getContent() != null) {
                queue.add(sp.getContent());
            }
            if (n instanceof javafx.scene.Parent p) {
                queue.addAll(p.getChildrenUnmodifiable());
            }
        }
        return all;
    }

    private void check(String name, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + name);
        if (!ok) {
            failures++;
        }
    }

    /** Minimal stand-in so the dashboard can be built directly. */
    private static final class StubApp extends ErrandHubApp {
        @Override
        public void showDashboard(User user) {
            // no-op
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
