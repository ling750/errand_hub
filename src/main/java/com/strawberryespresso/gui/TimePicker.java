package com.strawberryespresso.gui;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Alarm-style time picker: an hour field and a minute field, each with
 * crisp vector chevron stepper buttons that wrap around (00-23, 00-59).
 */
public class TimePicker {

    private final HBox root = new HBox(8);
    private final TextField hour = new TextField("12");
    private final TextField minute = new TextField("00");
    private final int[] values = {12, 0};

    public TimePicker() {
        styleField(hour, 2);
        styleField(minute, 2);

        hour.textProperty().addListener((obs, oldText, newText) -> {
            if (newText.matches("\\d{0,2}")) {
                values[0] = newText.isEmpty() ? 0 : Integer.parseInt(newText);
            } else {
                hour.setText(oldText);
            }
        });
        minute.textProperty().addListener((obs, oldText, newText) -> {
            if (newText.matches("\\d{0,2}")) {
                values[1] = newText.isEmpty() ? 0 : Integer.parseInt(newText);
            } else {
                minute.setText(oldText);
            }
        });

        VBox hourBox = stepperBox(hour, "hour", () -> step(0, +1), () -> step(0, -1));
        VBox minuteBox = stepperBox(minute, "minute", () -> step(1, +1), () -> step(1, -1));

        Label sep = new Label(":");
        sep.getStyleClass().add("label-section");
        HBox fields = new HBox(6);
        fields.setAlignment(Pos.CENTER);
        fields.getChildren().addAll(hourBox, sep, minuteBox);
        root.getChildren().add(fields);
    }

    public HBox getRoot() {
        return root;
    }

    /** hh:mm (zero-padded) for the chosen time. */
    public String timeText() {
        return String.format("%02d:%02d", values[0], values[1]);
    }

    /** Wraps hour 0-23 / minute 0-59 and refreshes the fields. */
    private void step(int field, int delta) {
        int v = values[field] + delta;
        int bound = field == 0 ? 24 : 60;
        v = ((v % bound) + bound) % bound;
        values[field] = v;
        if (field == 0) {
            hour.setText(String.format("%02d", v));
        } else {
            minute.setText(String.format("%02d", v));
        }
    }

    private void styleField(TextField field, int width) {
        field.getStyleClass().add("field");
        field.setPrefColumnCount(width);
        field.setAlignment(Pos.CENTER);
        field.setMaxWidth(48);
    }

    private VBox stepperBox(TextField field, String unit, Runnable up, Runnable down) {
        Button upButton = new Button();
        upButton.setGraphic(HubIcons.icon(HubIcons.CHEVRON_UP, 13, "#0f2926"));
        upButton.setAccessibleText("Increase " + unit);
        upButton.getStyleClass().add("stepper-button");
        upButton.setOnAction(e -> up.run());

        Button downButton = new Button();
        downButton.setGraphic(HubIcons.icon(HubIcons.CHEVRON_DOWN, 13, "#0f2926"));
        downButton.setAccessibleText("Decrease " + unit);
        downButton.getStyleClass().add("stepper-button");
        downButton.setOnAction(e -> down.run());

        VBox box = new VBox(2);
        box.setAlignment(Pos.CENTER);
        box.getChildren().addAll(upButton, field, downButton);
        return box;
    }
}
