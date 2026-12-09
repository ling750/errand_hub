package com.strawberryespresso.gui;

import java.util.function.Consumer;

import javafx.scene.control.Menu;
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
        MenuButton button = new MenuButton(prompt, HubIcons.icon(HubIcons.MAP_PIN, 14, "#0f766e"));
        button.setGraphicTextGap(8);
        button.getStyleClass().add("field");
        addCategoryMenus(button, onPick);
        return button;
    }

    private static void addCategoryMenus(MenuButton button, Consumer<String> onPick) {
        String[] categories = com.strawberryespresso.controller.CampusMap.getCategories();
        for (int i = 0; i < categories.length; i++) {
            Menu categoryMenu = new Menu(categories[i]);
            String[] items = com.strawberryespresso.controller.CampusMap.getLandmarksByCategory(categories[i]);
            for (int j = 0; j < items.length; j++) {
                final String choice = items[j];
                MenuItem item = new MenuItem(choice);
                item.setOnAction(e -> {
                    button.setText(choice);
                    if (onPick != null) onPick.accept(choice);
                });
                categoryMenu.getItems().add(item);
            }
            button.getItems().add(categoryMenu);
        }
    }

    /**
     * Like landmarkPicker but with a leading "Same as pickup" option for
     * drop-off pickers: picking it reports the on-site sentinel so the
     * errand has no delivery leg.
     */
    public static MenuButton landmarkPickerWithSame(String prompt, Consumer<String> onPick) {
        MenuButton button = new MenuButton(prompt, HubIcons.icon(HubIcons.FLAG, 14, "#0f766e"));
        button.setGraphicTextGap(8);
        button.getStyleClass().add("field");
        MenuItem same = new MenuItem("Same as pickup");
        same.setOnAction(e -> {
            button.setText("Same as pickup");
            if (onPick != null) onPick.accept(com.strawberryespresso.model.Errand.DROP_OFF_SAME);
        });
        button.getItems().add(same);
        addCategoryMenus(button, onPick);
        return button;
    }

    /**
     * Like landmarkPicker but with a leading "clear" option: picking it
     * resets the button text to the prompt and reports null (no filter).
     */
    public static MenuButton landmarkPickerWithClear(String prompt, Consumer<String> onPick) {
        MenuButton button = new MenuButton(prompt, HubIcons.icon(HubIcons.MAP_PIN, 14, "#0f766e"));
        button.setGraphicTextGap(8);
        button.getStyleClass().add("field");
        MenuItem clear = new MenuItem(prompt);
        clear.setOnAction(e -> {
            button.setText(prompt);
            if (onPick != null) onPick.accept(null);
        });
        button.getItems().add(clear);
        addCategoryMenus(button, onPick);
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
