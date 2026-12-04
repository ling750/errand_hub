package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.User;

import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Login and registration screen. Errors (wrong credentials, invalid
 * registration input) are shown inline in red, never as popups. Each
 * field carries a short label above it; the prompt text stays as the
 * in-field hint.
 */
public class LoginView {

    private final ErrandHubApp app;
    private final ErrandHubService hub;
    private final VBox root = new VBox(12);

    public LoginView(ErrandHubApp app, ErrandHubService hub) {
        this.app = app;
        this.hub = hub;
        buildLogin();
    }

    public VBox getRoot() {
        return root;
    }

    private void buildLogin() {
        root.getStyleClass().add("login-root");

        // white card panel holding the whole login form
        VBox card = new VBox(12);
        card.getStyleClass().add("login-card");
        card.setMaxWidth(384);

        Label title = new Label("Campus Errand Hub");
        title.getStyleClass().add("label-title");
        Label subtitle = new Label("Students running errands for students — Universiti Malaya.");
        subtitle.getStyleClass().add("label-muted");
        subtitle.setWrapText(true);
        subtitle.setMaxWidth(304);

        Label aiStatus = new Label(hub.isAiAvailable()
                ? "AI planner online" : "AI offline - planner falls back to deadline order");
        aiStatus.getStyleClass().add("ai-status");

        TextField userId = new TextField();
        userId.setPromptText("e.g. huiling");
        userId.getStyleClass().add("field");
        userId.setMaxWidth(264);
        PasswordField password = new PasswordField();
        password.getStyleClass().add("field");
        password.setMaxWidth(264);

        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);
        error.setAccessibleText("Login error");

        Button loginButton = new Button("Log in");
        Button registerButton = new Button("Register");
        registerButton.getStyleClass().add("button-quiet");
        loginButton.setDefaultButton(true);
        loginButton.setOnAction(e -> {
            User user = hub.login(userId.getText().trim(), password.getText());
            if (user == null) {
                error.setText("Unknown user ID or wrong password.");
                error.setManaged(true);
            } else {
                app.showDashboard(user);
            }
        });
        registerButton.setOnAction(e -> buildRegister());

        javafx.scene.layout.HBox buttonRow = new javafx.scene.layout.HBox(8);
        buttonRow.getChildren().addAll(loginButton, registerButton);
        card.getChildren().addAll(title, subtitle, aiStatus,
                fieldGroup("User ID", userId),
                fieldGroup("Password", password),
                error, buttonRow);

        root.getChildren().clear();
        root.getChildren().add(card);
    }

    /** Swaps the scene content to the registration form. */
    private void buildRegister() {
        TextField userId = new TextField();
        userId.getStyleClass().add("field");
        userId.setMaxWidth(264);
        TextField name = new TextField();
        name.getStyleClass().add("field");
        name.setMaxWidth(264);
        PasswordField password = new PasswordField();
        password.setPromptText("6+ characters");
        password.getStyleClass().add("field");
        password.setMaxWidth(264);

        // plain String[] backing arrays, selection stored in the field itself
        final String[] pickedLocation = {null};
        javafx.scene.control.MenuButton location = Picker.landmarkPicker("Choose landmark",
                value -> pickedLocation[0] = value);
        location.getStyleClass().add("field");
        location.setMaxWidth(264);

        CheckBox asRunner = new CheckBox("Start as Runner (unchecked = Requester)");

        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);
        error.setAccessibleText("Registration error");

        Button submit = new Button("Create account");
        submit.setDefaultButton(true);
        submit.setOnAction(e -> {
            try {
                User user = hub.register(userId.getText().trim(), name.getText().trim(),
                        password.getText(), asRunner.isSelected(),
                        pickedLocation[0] == null ? "" : pickedLocation[0]);
                app.showDashboard(user);
            } catch (InvalidInputException ex) {
                error.setText(ex.getMessage());
                error.setManaged(true);
            }
        });
        Button back = new Button("Back to login");
        back.getStyleClass().add("button-quiet");
        back.setOnAction(e -> buildLogin());

        Label heading = new Label("Create your account");
        heading.getStyleClass().add("label-section");

        root.getChildren().clear();
        // registration also sits in a white card panel
        VBox card = new VBox(12);
        card.getStyleClass().add("login-card");
        card.setMaxWidth(384);
        javafx.scene.layout.HBox buttonRow = new javafx.scene.layout.HBox(8);
        buttonRow.getChildren().addAll(submit, back);
        card.getChildren().addAll(heading,
                fieldGroup("User ID", userId),
                fieldGroup("Full name", name),
                fieldGroup("Password", password),
                fieldGroup("Base location", location),
                asRunner, error, buttonRow);
        root.getChildren().add(card);
    }

    /** Label and field as one tight group (2px inside; the parent's gap separates groups). */
    private javafx.scene.layout.VBox fieldGroup(String text, javafx.scene.Node field) {
        javafx.scene.layout.VBox group = new javafx.scene.layout.VBox(2);
        Label label = new Label(text);
        label.getStyleClass().add("field-label");
        group.getChildren().addAll(label, field);
        return group;
    }

    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("field-label");
        return l;
    }
}
