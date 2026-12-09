package com.strawberryespresso;

import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Reproduces showNoChangesNotice exactly and watches isShowing() for 8s.
 * If the dialog auto-closes, we'll see showing=true flip to false.
 */
public class NoticeProbe extends Application {

    @Override
    public void start(Stage stage) {
        Button open = new Button("open notice");
        open.setOnAction(ev -> showNotice());
        VBox root = new VBox(20, open);
        root.setAlignment(Pos.CENTER);
        Scene scene = new Scene(root, 600, 400);
        scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
    }

    /** Copy of RunnerDashboard.showNoChangesNotice + showing watcher. */
    private void showNotice() {
        Dialog<Void> notice = new Dialog<>();
        notice.setTitle("Weekly report");
        notice.setHeaderText("No changes detected. Generation stopped");
        VBox body = new VBox(8);
        body.getStyleClass().add("login-card");
        Label text = new Label("Nothing new was completed, paid or rated since the "
                + "stored report, so nothing was regenerated (no AI call).");
        text.getStyleClass().add("label-muted");
        text.setWrapText(true);
        text.setMaxWidth(360);
        body.getChildren().add(text);
        notice.getDialogPane().setContent(body);
        notice.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        notice.initOwner(null);
        notice.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        notice.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        Button close = (Button) notice.getDialogPane().lookupButton(ButtonType.CLOSE);
        if (close != null) close.setDefaultButton(true);
        Button hidden = (Button) notice.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (hidden != null) { hidden.setVisible(false); hidden.setManaged(false); }

        // watch showing state every 500ms for 8s AFTER showAndWait returns? No:
        // showAndWait blocks, so watch BEFORE blocking via a pre-armed timeline
        Dialog<Void> ref = notice;
        Timeline watch = new Timeline(new KeyFrame(Duration.millis(500), ev -> {
            boolean showing = ref.isShowing();
            System.out.println("PROBE t+" + (watchCycle++ * 500) + "ms isShowing=" + showing
                    + " windows=" + javafx.stage.Window.getWindows().size());
        }));
        watch.setCycleCount(16);
        watch.play();

        PauseTransition stop = new PauseTransition(Duration.seconds(9));
        stop.setOnFinished(ev -> {
            System.out.println("PROBE final isShowing=" + ref.isShowing());
            System.out.println(ref.isShowing() ? "VERDICT: STAYS OPEN (no auto-close)"
                    : "VERDICT: AUTO-CLOSED - bug reproduced");
            Platform.exit();
            System.exit(0);
        });
        stop.play();

        notice.showAndWait();
        System.out.println("PROBE showAndWait returned (dialog closed by user or auto)");
    }

    static int watchCycle = 0;

    public static void main(String[] args) {
        launch(args);
    }
}
