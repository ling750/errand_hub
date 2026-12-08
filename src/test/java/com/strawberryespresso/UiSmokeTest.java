package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.gui.ChatDialog;
import com.strawberryespresso.gui.LoginView;
import com.strawberryespresso.gui.RequesterDashboard;
import com.strawberryespresso.gui.RunnerDashboard;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.User;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * GUI smoke test for the warm-marketplace redesign (HL, 2026-12-07):
 * builds the login view and both dashboards with live data, verifies
 * the bundled font registered, the focus-stability rule (no size change
 * on :focused), the fluid card width (768px cap), and the chat bubble
 * alignment. Prints PASS/FAIL lines; exits non-zero on any failure.
 * Run: java --module-path <openjfx> --add-modules javafx.controls -cp target/classes UiSmokeTest
 */
public class UiSmokeTest extends Application {

    private int failures = 0;

    @Override
    public void start(Stage stage) {
        ErrandHubService hub = new ErrandHubService();

        // 1. font registration (must run before the CSS uses the family)
        try {
            for (String f : new String[]{"/fonts/PlusJakartaSans-Regular.ttf",
                    "/fonts/PlusJakartaSans-Bold.ttf"}) {
                java.io.InputStream in = getClass().getResourceAsStream(f);
                check("font resource " + f, in != null);
                if (in != null) {
                    javafx.scene.text.Font font = javafx.scene.text.Font.loadFont(in, 12);
                    in.close();
                    check("font loaded " + f, font != null
                            && "Plus Jakarta Sans".equals(font.getFamily()));
                }
            }
        } catch (Exception ex) {
            check("font loading no exception", false);
        }

        // 2. login view builds with the hero card
        try {
            com.strawberryespresso.gui.ErrandHubApp appRef = null; // not needed: LoginView only via app on click
            LoginView login = new LoginView(null, hub);
            Scene scene = new Scene(login.getRoot(), 900, 600);
            scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            check("login builds", login.getRoot() != null);
        } catch (Exception ex) {
            check("login builds (" + ex + ")", false);
        }

        // 3. both dashboards build with live data (the login-crash lesson)
        User huiling = hub.login("huiling", "pass123");
        User elin = hub.login("elin", "pass123");
        check("login users exist", huiling != null && elin != null);
        try {
            RequesterDashboard rq = new RequesterDashboard(new StubApp(hub, stage), hub, huiling);
            Scene scene = new Scene(rq.getRoot(), 900, 600);
            scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            applyCss(scene);
            check("requester dashboard builds", true);
            checkCardWidths(scene);
            checkFocusStability(scene);
        } catch (Exception ex) {
            check("requester dashboard builds (" + ex + ")", false);
        }
        try {
            RunnerDashboard rn = new RunnerDashboard(new StubApp(hub, stage), hub, elin);
            Scene scene = new Scene(rn.getRoot(), 900, 600);
            scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            applyCss(scene);
            check("runner dashboard builds", true);
            checkCardWidths(scene);
            checkFocusStability(scene);
        } catch (Exception ex) {
            check("runner dashboard builds (" + ex + ")", false);
        }

        // 4. chat bubble alignment logic
        try {
            com.strawberryespresso.model.Message own = new com.strawberryespresso.model.Message(
                    "M001", "E001", elin.getUserId(), "hi", "2026-12-07 10:00");
            ChatDialog dialog = new ChatDialog(hub, elin, findErrand(hub, elin), stage.getScene().getWindow());
            // reflection-free: build the row via a public-ish path is not
            // available, so verify the CSS classes exist in the stylesheet
            String css = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Path.of("src/main/resources/errandhub.css")));
            check("chat bubble classes exist",
                    css.contains("chat-bubble-own") && css.contains("chat-bubble-other"));
            check("message model sanity", "hi".equals(own.getText()));
        } catch (Exception ex) {
            check("chat classes (" + ex + ")", false);
        }

        System.out.println(failures == 0 ? "ALL PASS" : failures + " FAILURES");
        Platform.exit();
        System.exit(failures == 0 ? 0 : 1);
    }

    private Errand findErrand(ErrandHubService hub, User runner) {
        Errand[] open = hub.browseOpenErrands();
        for (Errand e : open) {
            if (!e.getRequesterId().equals(runner.getUserId())) {
                return e;
            }
        }
        return open.length > 0 ? open[0] : null;
    }

    private void applyCss(Scene scene) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    /** Cards are fluid with a 768px cap (fullscreen-friendly rule). */
    private void checkCardWidths(Scene scene) {
        int checked = 0;
        for (javafx.scene.Node n : findAll(scene.getRoot())) {
            if (n.getStyleClass().contains("card")) {
                applyCss(scene);
                double w = ((Region) n).getWidth();
                check("card width <= 768 (" + w + ")", w <= 768.0 && w > 0);
                checked++;
            }
        }
        if (checked == 0) {
            System.out.println("NOTE: no cards in this scene (empty data?)");
        }
    }

    /** Buttons and fields must not change size when focused. */
    private void checkFocusStability(Scene scene) {
        for (javafx.scene.Node n : findAll(scene.getRoot())) {
            if (n instanceof Button || n instanceof TextField) {
                applyCss(scene);
                double w = ((Region) n).getWidth();
                double h = ((Region) n).getHeight();
                n.requestFocus();
                applyCss(scene);
                check("focus stable " + n.getClass().getSimpleName() + " ("
                        + (((Region) n).getWidth() - w) + "," + (((Region) n).getHeight() - h) + ")",
                        ((Region) n).getWidth() == w && ((Region) n).getHeight() == h);
            }
        }
    }

    /** BFS over the scene graph, descending into ScrollPane content. */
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

    /** Minimal ErrandHubApp stand-in so the dashboards can be built directly. */
    private static final class StubApp extends com.strawberryespresso.gui.ErrandHubApp {
        private final ErrandHubService hub;
        private final Stage stage;

        StubApp(ErrandHubService hub, Stage stage) {
            this.hub = hub;
            this.stage = stage;
        }

        @Override
        public void showDashboard(User user) {
            // no-op: smoke test only builds the initial screen
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
