package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.User;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Login and registration screen: a split hero - deep teal brand panel
 * (what the app does) beside a white form card. Errors (wrong
 * credentials, invalid registration input) are shown inline in red,
 * never as popups. Each field carries a short label above it; the
 * prompt text stays as the in-field hint.
 */
public class LoginView {

    private final ErrandHubApp app;
    private final ErrandHubService hub;
    private final VBox root = new VBox();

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
        root.setAlignment(Pos.CENTER);
        root.getChildren().clear();
        root.getChildren().add(buildRow(buildHero(), buildLoginCard()));
    }

    /** Left brand panel: full-bleed delivery photo with a dark tint and
     *  the brand text overlaid (reference: split login layouts put the
     *  image on the panel behind the text). */
    private StackPane buildHero() {
        final double HERO_W = 300;
        final double HERO_H = 400;
        Image photo = null;
        try {
            java.io.InputStream in = getClass().getResourceAsStream("/images/login-delivery.png");
            if (in != null) {
                photo = new Image(in);
                in.close();
            }
        } catch (Exception ex) {
            // decorative only: panel falls back to the plain teal
        }
        StackPane hero = new StackPane();
        hero.getStyleClass().add("login-hero");
        if (photo != null && !photo.isError()) {
            ImageView view = new ImageView(photo);
            // crop-to-fill (never stretch): a centred viewport whose
            // aspect matches the panel exactly, so the photo is scaled
            // uniformly and only the overflow is cropped away
            double targetAspect = HERO_W / HERO_H;
            double imgAspect = photo.getWidth() / photo.getHeight();
            double cropW;
            double cropH;
            if (imgAspect > targetAspect) {
                cropH = photo.getHeight();
                cropW = cropH * targetAspect;
            } else {
                cropW = photo.getWidth();
                cropH = cropW / targetAspect;
            }
            double cropX = (photo.getWidth() - cropW) / 2;
            double cropY = (photo.getHeight() - cropH) / 2;
            view.setViewport(new javafx.geometry.Rectangle2D(cropX, cropY, cropW, cropH));
            view.setPreserveRatio(false);
            view.setFitWidth(HERO_W);
            view.setFitHeight(HERO_H);
            hero.getChildren().add(view);
            // dark scrim over the photo so the overlaid text stays readable
            Region scrim = new Region();
            scrim.getStyleClass().add("login-scrim");
            hero.getChildren().add(scrim);
        }

        VBox overlay = new VBox(8);
        overlay.getStyleClass().add("login-overlay");
        Region brandDot = new Region();
        brandDot.getStyleClass().add("brand-dot");
        Label brand = new Label("Errand Hub");
        brand.getStyleClass().add("login-brand");
        HBox brandRow = new HBox(8, brandDot, brand);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(brandRow, new javafx.geometry.Insets(0, 0, 8, 0));

        Label tagline = new Label("Students running errands for students.");
        tagline.getStyleClass().add("login-tagline");
        VBox.setMargin(tagline, new javafx.geometry.Insets(0, 0, 16, 0));

        Label feature1 = new Label("Post errands - parcels, food, groceries, printing.");
        feature1.getStyleClass().add("login-feature");
        Label feature2 = new Label("Runners earn flexible income between classes.");
        feature2.getStyleClass().add("login-feature");
        Label feature3 = new Label("AI route planner and smart matching built in.");
        feature3.getStyleClass().add("login-feature");

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        Label aiStatus = new Label(hub.isAiAvailable()
                ? "AI planner online" : "AI offline - planner falls back to deadline order");
        aiStatus.getStyleClass().add("ai-pill");

        overlay.getChildren().addAll(brandRow, tagline, feature1, feature2, feature3,
                spacer, aiStatus);
        hero.getChildren().add(overlay);
        return hero;
    }

    /** Right form card: login fields and buttons. */
    private VBox buildLoginCard() {
        VBox card = new VBox(8);
        card.getStyleClass().add("login-card");

        Label heading = new Label("Welcome back");
        heading.getStyleClass().add("login-heading");
        Label sub = new Label("Log in or create an account to get started.");
        sub.getStyleClass().add("label-muted");
        VBox.setMargin(sub, new javafx.geometry.Insets(0, 0, 12, 0));

        TextField userId = new TextField();
        userId.setPromptText("e.g. huiling");
        userId.getStyleClass().add("field");
        PasswordField password = new PasswordField();
        password.getStyleClass().add("field");
        TextField visiblePassword = new TextField();
        visiblePassword.getStyleClass().add("field");
        visiblePassword.textProperty().bindBidirectional(password.textProperty());
        visiblePassword.setVisible(false);
        visiblePassword.setManaged(false);

        CheckBox showPassword = new CheckBox("Show password");
        showPassword.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
            visiblePassword.setVisible(isSelected);
            visiblePassword.setManaged(isSelected);
            password.setVisible(!isSelected);
            password.setManaged(!isSelected);
        });

        VBox passwordContainer = new VBox(6, password, visiblePassword, showPassword);
        HBox.setHgrow(userId, Priority.ALWAYS);

        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);
        error.setAccessibleText("Login error");

        Button loginButton = new Button("Log in");
        Button registerButton = new Button("Register");
        registerButton.getStyleClass().add("button-quiet");
        loginButton.setDefaultButton(true);
        loginButton.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(loginButton, Priority.NEVER);
        HBox.setHgrow(loginButton, Priority.ALWAYS);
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

        HBox buttonRow = new HBox(8);
        buttonRow.getChildren().addAll(loginButton, registerButton);

        card.getChildren().addAll(heading, sub,
                fieldGroup("User ID", userId),
                fieldGroup("Password", passwordContainer),
                error, buttonRow);
        return card;
    }

    /** Swaps the scene content to the registration form (same layout). */
    private void buildRegister() {
        root.getChildren().clear();

        TextField userId = new TextField();
        userId.getStyleClass().add("field");
        TextField name = new TextField();
        name.getStyleClass().add("field");
        PasswordField password = new PasswordField();
        password.setPromptText("6+ characters");
        password.getStyleClass().add("field");

        // plain String[] backing arrays, selection stored in the field itself
        final String[] pickedLocation = {null};
        javafx.scene.control.MenuButton location = Picker.landmarkPicker("Choose landmark",
                value -> pickedLocation[0] = value);
        location.getStyleClass().add("field");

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

        VBox card = new VBox(8);
        card.getStyleClass().add("login-card");

        Label heading = new Label("Create your account");
        heading.getStyleClass().add("login-heading");
        Label sub = new Label("Join Errand Hub as a requester or a runner.");
        sub.getStyleClass().add("label-muted");
        VBox.setMargin(sub, new javafx.geometry.Insets(0, 0, 12, 0));

        HBox buttonRow = new HBox(8);
        buttonRow.getChildren().addAll(submit, back);
        card.getChildren().addAll(heading, sub,
                fieldGroup("User ID", userId),
                fieldGroup("Full name", name),
                fieldGroup("Password", passwordWithToggle(password)),
                fieldGroup("Base location", location),
                asRunner, error, buttonRow);

        root.getChildren().add(buildRow(buildHero(), card));
    }

    /** The split hero row: brand panel (photo + overlay) + form card. */
    private HBox buildRow(StackPane hero, VBox card) {
        HBox row = new HBox(0);
        row.setAlignment(Pos.CENTER);
        row.getChildren().addAll(hero, card);
        return row;
    }
    private VBox passwordWithToggle(PasswordField password) {
        TextField visiblePassword = new TextField();
        visiblePassword.getStyleClass().add("field");
        visiblePassword.textProperty().bindBidirectional(password.textProperty());
        visiblePassword.setVisible(false);
        visiblePassword.setManaged(false);

        CheckBox showPassword = new CheckBox("Show password");
        showPassword.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
            visiblePassword.setVisible(isSelected);
            visiblePassword.setManaged(isSelected);
            password.setVisible(!isSelected);
            password.setManaged(!isSelected);
        });

        return new VBox(6, password, visiblePassword, showPassword);
    }

    /** Label and field as one tight group (2px inside; the parent's gap separates groups). */
    private VBox fieldGroup(String text, javafx.scene.Node field) {
        VBox group = new VBox(2);
        Label label = new Label(text);
        label.getStyleClass().add("field-label");
        group.getChildren().addAll(label, field);
        return group;
    }
}
