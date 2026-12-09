package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.User;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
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
 * Login and registration screen: a split hero - full-bleed delivery photo
 * with a deep teal gradient scrim on the left beside a crisp white form
 * card on the right. Errors are shown inline, never as popups.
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
        VBox card = buildLoginCard();
        root.getChildren().add(buildRow(buildHero(), card));
        HubMotion.swapCard(card, -10);
    }

    /** Left brand panel: full-bleed delivery photo with a teal gradient scrim and icon-led highlights. */
    private StackPane buildHero() {
        final double HERO_W = 360;
        final double HERO_H = 480;
        Image photo = null;
        try {
            java.io.InputStream in = getClass().getResourceAsStream("/images/login-delivery.png");
            if (in != null) {
                photo = new Image(in);
                in.close();
            }
        } catch (Exception ex) {
            // decorative only: panel falls back to solid teal
        }
        StackPane hero = new StackPane();
        hero.getStyleClass().add("login-hero");
        if (photo != null && !photo.isError()) {
            ImageView view = new ImageView(photo);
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
            Region scrim = new Region();
            scrim.getStyleClass().add("login-scrim");
            hero.getChildren().add(scrim);
        }

        VBox overlay = new VBox(10);
        overlay.getStyleClass().add("login-overlay");

        StackPane brandIcon = HubIcons.icon(HubIcons.PACKAGE, 24, "#fdba74");
        Label brand = new Label("Errand Hub");
        brand.getStyleClass().add("login-brand");
        HBox brandRow = new HBox(10, brandIcon, brand);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(brandRow, new Insets(0, 0, 4, 0));

        Label tagline = new Label("Students running errands for students.");
        tagline.getStyleClass().add("login-tagline");
        VBox.setMargin(tagline, new Insets(0, 0, 14, 0));

        HBox feature1 = heroFeature(HubIcons.PACKAGE, "Post errands - parcels, food, groceries, printing.");
        HBox feature2 = heroFeature(HubIcons.WALLET, "Runners earn flexible income between classes.");
        HBox feature3 = heroFeature(HubIcons.ROUTE, "AI route planner and smart matching built in.");

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        Label aiStatus = new Label(
                hub.isAiAvailable() ? "AI planner online" : "AI offline - deadline fallback",
                HubIcons.icon(HubIcons.CPU, 13, "#ccfbf1"));
        aiStatus.setGraphicTextGap(6);
        aiStatus.getStyleClass().add("ai-pill");

        Label cloudStatus = new Label(hub.cloudStatus(),
                HubIcons.icon(HubIcons.CHECK_CIRCLE, 13, "#ccfbf1"));
        cloudStatus.setGraphicTextGap(6);
        cloudStatus.getStyleClass().add("ai-pill");

        overlay.getChildren().addAll(brandRow, tagline, feature1, feature2, feature3,
                spacer, aiStatus, cloudStatus);
        hero.getChildren().add(overlay);
        return hero;
    }

    private HBox heroFeature(String iconPath, String text) {
        Label lbl = new Label(text);
        lbl.getStyleClass().add("login-feature");
        HBox row = new HBox(10, HubIcons.icon(iconPath, 16, "#99f6e4"), lbl);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }

    /** Right form card: login fields and buttons. */
    private VBox buildLoginCard() {
        VBox card = new VBox(10);
        card.getStyleClass().add("login-card");

        Label heading = new Label("Welcome back");
        heading.getStyleClass().add("login-heading");
        Label sub = new Label("Log in or create an account to get started.");
        sub.getStyleClass().add("label-muted");
        VBox.setMargin(sub, new Insets(0, 0, 8, 0));

        TextField userId = new TextField();
        userId.setPromptText("e.g. huiling");
        userId.getStyleClass().add("field");
        PasswordField password = new PasswordField();
        password.setPromptText("Enter your password");
        password.getStyleClass().add("field");

        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);
        error.setAccessibleText("Login error");

        Button loginButton = new Button("Log in", HubIcons.icon(HubIcons.ARROW_RIGHT, 15, "#ffffff"));
        loginButton.setContentDisplay(ContentDisplay.RIGHT);
        loginButton.setGraphicTextGap(8);
        Button registerButton = new Button("Register", HubIcons.icon(HubIcons.USER, 15, "#0f2926"));
        registerButton.setGraphicTextGap(6);
        registerButton.getStyleClass().add("button-quiet");
        loginButton.setDefaultButton(true);
        loginButton.setMaxWidth(Double.MAX_VALUE);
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

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        HBox buttonRow = new HBox(8, loginButton, registerButton);
        card.getChildren().addAll(heading, sub,
                fieldGroup("User ID", userId),
                fieldGroup("Password", passwordWithToggle(password)),
                error, spacer, buttonRow);
        return card;
    }

    /** Swaps the scene content to the registration form (same layout). */
    private void buildRegister() {
        root.getChildren().clear();

        TextField userId = new TextField();
        userId.setPromptText("e.g. ahmad");
        userId.getStyleClass().add("field");
        TextField name = new TextField();
        name.setPromptText("Your display name");
        name.getStyleClass().add("field");
        PasswordField password = new PasswordField();
        password.setPromptText("6+ characters");
        password.getStyleClass().add("field");

        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);
        error.setAccessibleText("Registration error");

        Button submit = new Button("Create account",
                HubIcons.icon(HubIcons.CHECK_CIRCLE, 15, "#ffffff"));
        submit.setGraphicTextGap(6);
        submit.setDefaultButton(true);
        submit.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(submit, Priority.ALWAYS);
        submit.setOnAction(e -> {
            try {
                User user = hub.register(userId.getText().trim(), name.getText().trim(),
                        password.getText(), false);
                app.showDashboard(user);
            } catch (InvalidInputException ex) {
                error.setText(ex.getMessage());
                error.setManaged(true);
            }
        });
        Button back = new Button("Back", HubIcons.icon(HubIcons.CHEVRON_LEFT, 15, "#0f2926"));
        back.setGraphicTextGap(4);
        back.getStyleClass().add("button-quiet");
        back.setOnAction(e -> buildLogin());

        VBox card = new VBox(10);
        card.getStyleClass().add("login-card");

        Label heading = new Label("Create your account");
        heading.getStyleClass().add("login-heading");
        Label sub = new Label("Join Errand Hub - every account starts as a requester.");
        sub.getStyleClass().add("label-muted");
        VBox.setMargin(sub, new Insets(0, 0, 6, 0));

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        HBox buttonRow = new HBox(8, submit, back);
        card.getChildren().addAll(heading, sub,
                fieldGroup("User ID", userId),
                fieldGroup("Full name", name),
                fieldGroup("Password", passwordWithToggle(password)),
                error, spacer, buttonRow);

        root.getChildren().add(buildRow(buildHero(), card));
        HubMotion.swapCard(card, 10);
    }

    private HBox buildRow(StackPane hero, VBox card) {
        HBox row = new HBox(0);
        row.setAlignment(Pos.CENTER);
        row.getChildren().addAll(hero, card);
        return row;
    }

    /** Password field with an in-field eye icon toggle on the right edge. */
    private StackPane passwordWithToggle(PasswordField password) {
        TextField visiblePassword = new TextField();
        visiblePassword.getStyleClass().add("field");
        visiblePassword.setPromptText(password.getPromptText());
        visiblePassword.textProperty().bindBidirectional(password.textProperty());
        visiblePassword.setVisible(false);
        visiblePassword.setManaged(false);

        StackPane eyeClosed = HubIcons.icon(HubIcons.EYE, 16, "#475569");
        StackPane eyeOpen = HubIcons.icon(HubIcons.EYE_OFF, 16, "#0f766e");

        Button toggle = new Button();
        toggle.getStyleClass().add("icon-field-btn");
        toggle.setGraphic(eyeClosed);
        toggle.setAccessibleText("Show or hide password");
        toggle.setFocusTraversable(false);

        final boolean[] shown = {false};
        toggle.setOnAction(e -> {
            shown[0] = !shown[0];
            visiblePassword.setVisible(shown[0]);
            visiblePassword.setManaged(shown[0]);
            password.setVisible(!shown[0]);
            password.setManaged(!shown[0]);
            toggle.setGraphic(shown[0] ? eyeOpen : eyeClosed);
        });

        StackPane holder = new StackPane(password, visiblePassword, toggle);
        holder.getStyleClass().add("icon-field-holder");
        StackPane.setAlignment(toggle, Pos.CENTER_RIGHT);
        StackPane.setMargin(toggle, new Insets(0, 6, 0, 0));
        return holder;
    }

    private VBox fieldGroup(String text, javafx.scene.Node field) {
        VBox group = new VBox(4);
        Label label = new Label(text);
        label.getStyleClass().add("field-label");
        group.getChildren().addAll(label, field);
        return group;
    }
}
