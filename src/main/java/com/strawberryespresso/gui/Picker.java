package com.strawberryespresso.gui;

import java.util.function.Consumer;

import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;

/**
 * Picker controls built from plain arrays (no ObservableList, in line with
 * the course rule against java.util Collections for object storage).
 */
public final class Picker {

    private Picker() {
    }

    /** Menu of the 10 campus landmarks; the chosen value goes to onPick. */
    public static MenuButton landmarkPicker(String prompt, Consumer<String> onPick) {
        String[] landmarks = com.strawberryespresso.controller.CampusMap.getLandmarks();
        return stringPicker(prompt, landmarks, onPick);
    }

    /**
     * Like landmarkPicker but with a leading "clear" option: picking it
     * resets the button text to the prompt and reports null (no filter).
     */
    public static MenuButton landmarkPickerWithClear(String prompt, Consumer<String> onPick) {
        String[] landmarks = com.strawberryespresso.controller.CampusMap.getLandmarks();
        MenuButton button = new MenuButton(prompt);
        button.getStyleClass().add("field");
        MenuItem clear = new MenuItem(prompt);
        clear.setOnAction(e -> {
            button.setText(prompt);
            onPick.accept(null);
        });
        button.getItems().add(clear);
        for (int i = 0; i < landmarks.length; i++) {
            final String option = landmarks[i];
            MenuItem item = new MenuItem(option);
            item.setOnAction(e -> {
                button.setText(option);
                onPick.accept(option);
            });
            button.getItems().add(item);
        }
        return button;
    }

    /** Menu of arbitrary string options; selection updates the button text. */
    public static MenuButton stringPicker(String prompt, String[] options, Consumer<String> onPick) {
        MenuButton button = new MenuButton(prompt);
        button.getStyleClass().add("field");
        for (int i = 0; i < options.length; i++) {
            final String option = options[i];
            MenuItem item = new MenuItem(option);
            item.setOnAction(e -> {
                button.setText(option);
                onPick.accept(option);
            });
            button.getItems().add(item);
        }
        return button;
    }
}
