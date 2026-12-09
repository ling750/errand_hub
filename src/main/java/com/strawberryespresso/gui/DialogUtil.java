package com.strawberryespresso.gui;

import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;

import javafx.scene.control.Alert;

/**
 * Alert dialogs for the three custom exceptions. Each has a distinct,
 * screenshot-friendly title so the report can show all three clearly.
 */
public final class DialogUtil {

    private DialogUtil() {
    }

    /** Invalid input from a form (bad payment, unknown location, past deadline...). */
    public static void showInvalidInput(InvalidInputException ex) {
        alert(Alert.AlertType.WARNING, "Invalid input", ex.getMessage());
    }

    /** Errand ID that does not exist. */
    public static void showErrandNotFound(ErrandNotFoundException ex) {
        alert(Alert.AlertType.WARNING, "Errand not found", ex.getMessage());
    }

    /** A valid request that the business rules reject (own errand, wrong status...). */
    public static void showBusinessRule(BusinessRuleException ex) {
        alert(Alert.AlertType.WARNING, "Not allowed", ex.getMessage());
    }

    private static void alert(Alert.AlertType type, String title, String message) {
        Alert dialog = new Alert(type);
        dialog.setTitle("Campus Errand Hub");
        // own the dialog to the main window when it exists: an ownerless
        // dialog can appear behind a maximized window
        if (!javafx.stage.Window.getWindows().isEmpty()) {
            dialog.initOwner(javafx.stage.Window.getWindows().get(0));
        }
        dialog.setHeaderText(title);
        dialog.setGraphic(HubIcons.icon(HubIcons.ALERT_TRIANGLE, 24, "#ea580c"));
        dialog.setContentText(message);
        dialog.getDialogPane().getStylesheets().add(
                DialogUtil.class.getResource("/errandhub.css").toExternalForm());
        dialog.showAndWait();
    }
}
