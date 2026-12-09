package com.strawberryespresso.gui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.function.BiConsumer;

/**
 * Unified profile view for both Runner and Requester roles, styled via
 * errandhub.css tokens and HubIcons vector iconography.
 */
public class RunnerProfileView extends VBox {

    private final Label pageTitle = new Label("Runner Profile");
    private final StackPane avatarContainer = new StackPane();
    private final Circle avatarCircle = new Circle(40);
    private final Label initialsLabel = new Label();
    private final TextField nameField = new TextField();
    private final Label usernameLabel = new Label();
    private final HBox ratingRow = new HBox(8);

    private final Label firstStatTitle = new Label("TOTAL EARNINGS");
    private final Label secondStatTitle = new Label("COMPLETED ERRANDS");
    private final Label totalEarningsLabel = new Label("RM 0.00");
    private final Label completedCountLabel = new Label("0 Jobs");

    private final Label historyTitle = new Label("Earnings History");
    private final Label amountHead = new Label("Earned (RM)");
    private final VBox historyRows = new VBox(0);

    private String currentPhotoPath = null;
    private BiConsumer<String, String> onSaveCallback;

    public RunnerProfileView(String username, String fullName, double rating, String photoPath) {
        this.currentPhotoPath = photoPath;

        setSpacing(16);
        setPadding(new Insets(0));
        setMaxWidth(840);

        HBox titleRow = new HBox(10, HubIcons.icon(HubIcons.USER, 20, "#0d9488"), pageTitle);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        pageTitle.getStyleClass().add("label-section");

        VBox profileCard = createCard();
        HBox topProfileRow = new HBox(20);
        topProfileRow.setAlignment(Pos.CENTER_LEFT);

        VBox photoBox = new VBox(8);
        photoBox.setAlignment(Pos.CENTER);

        avatarCircle.setFill(Color.web("#e6f7f4"));
        initialsLabel.getStyleClass().add("label-title");
        avatarContainer.getChildren().addAll(avatarCircle, initialsLabel);
        avatarContainer.setPrefSize(80, 80);
        avatarContainer.setMaxSize(80, 80);

        loadAvatarImage(photoPath, fullName);

        Button changePhotoBtn = new Button("Change Photo", HubIcons.icon(HubIcons.CAMERA, 13, "#0f2926"));
        changePhotoBtn.setGraphicTextGap(6);
        changePhotoBtn.getStyleClass().add("button-quiet");
        changePhotoBtn.setOnAction(e -> chooseNewPhoto());

        photoBox.getChildren().addAll(avatarContainer, changePhotoBtn);

        VBox detailsBox = new VBox(8);
        detailsBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(detailsBox, Priority.ALWAYS);

        nameField.setText(fullName);
        nameField.setPromptText("Enter display name");
        nameField.getStyleClass().add("field");
        nameField.setPrefWidth(240);

        Button saveBtn = new Button("Save Changes", HubIcons.icon(HubIcons.CHECK_CIRCLE, 14, "#ffffff"));
        saveBtn.setGraphicTextGap(6);
        saveBtn.setOnAction(e -> saveProfileChanges());

        HBox nameRow = new HBox(10, nameField, saveBtn);
        nameRow.setAlignment(Pos.CENTER_LEFT);

        ratingRow.setAlignment(Pos.CENTER_LEFT);
        updateRatingDisplay(rating);

        usernameLabel.setText("Username: @" + username);
        usernameLabel.getStyleClass().add("label-muted");

        detailsBox.getChildren().addAll(nameRow, usernameLabel, ratingRow);
        topProfileRow.getChildren().addAll(photoBox, detailsBox);
        profileCard.getChildren().add(topProfileRow);

        HBox statsRow = new HBox(14);
        VBox earningsCard = createStatCard(firstStatTitle, totalEarningsLabel, HubIcons.WALLET, "#0d9488");
        VBox jobsCard = createStatCard(secondStatTitle, completedCountLabel, HubIcons.CLIPBOARD_LIST, "#0f766e");
        HBox.setHgrow(earningsCard, Priority.ALWAYS);
        HBox.setHgrow(jobsCard, Priority.ALWAYS);
        statsRow.getChildren().addAll(earningsCard, jobsCard);

        VBox historyCard = createCard();
        VBox.setVgrow(historyCard, Priority.ALWAYS);

        HBox historyHead = new HBox(8, HubIcons.icon(HubIcons.FILE_TEXT, 16, "#0d9488"), historyTitle);
        historyHead.setAlignment(Pos.CENTER_LEFT);
        historyTitle.getStyleClass().add("label-rowhead");

        VBox.setVgrow(historyRows, Priority.ALWAYS);
        historyCard.getChildren().addAll(historyHead, historyRows);

        getChildren().addAll(titleRow, profileCard, statsRow, historyCard);
    }

    private void updateRatingDisplay(double rating) {
        ratingRow.getChildren().clear();
        HBox starBox = StarRating.displayFor((int) Math.round(rating), 18);
        Label ratingText = new Label(rating > 0 ? String.format("%.1f stars", rating) : "No ratings yet");
        ratingText.getStyleClass().add("label-muted");
        ratingRow.getChildren().addAll(starBox, ratingText);
    }

    private void chooseNewPhoto() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Profile Picture");
        File selected = chooser.showOpenDialog(getScene().getWindow());
        if (selected != null) {
            AvatarCropperDialog.show(getScene().getWindow(), selected, "data/avatars", croppedUri -> {
                currentPhotoPath = croppedUri;
                String currentName = nameField.getText().trim();
                loadAvatarImage(currentPhotoPath, currentName);
                if (onSaveCallback != null && !currentName.isEmpty()) {
                    onSaveCallback.accept(currentName, currentPhotoPath);
                }
            });
        }
    }

    private void saveProfileChanges() {
        String updatedName = nameField.getText().trim();
        if (updatedName.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Name cannot be empty.");
            return;
        }
        loadAvatarImage(currentPhotoPath, updatedName);
        if (onSaveCallback != null) {
            onSaveCallback.accept(updatedName, currentPhotoPath);
        }
        showAlert(Alert.AlertType.INFORMATION, "Profile updated!");
    }

    private void showAlert(Alert.AlertType type, String msg) {
        Alert alert = new Alert(type, msg);
        if (getScene() != null && getScene().getWindow() != null) {
            alert.initOwner(getScene().getWindow());
        }
        alert.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        alert.showAndWait();
    }

    private void loadAvatarImage(String photoPath, String fullName) {
        try {
            if (photoPath != null && !photoPath.isBlank()) {
                Image img = new Image(photoPath, false);
                if (!img.isError() && img.getWidth() > 0) {
                    avatarCircle.setFill(new ImagePattern(img));
                    initialsLabel.setVisible(false);
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        avatarCircle.setFill(Color.web("#e6f7f4"));
        initialsLabel.setText(extractInitials(fullName));
        initialsLabel.setVisible(true);
    }

    private String extractInitials(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] words = name.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        int count = Math.min(words.length, 2);
        for (int i = 0; i < count; i++) {
            if (!words[i].isEmpty()) {
                sb.append(Character.toUpperCase(words[i].charAt(0)));
            }
        }
        return sb.length() > 0 ? sb.toString() : "?";
    }

    public void setOnSaveProfile(BiConsumer<String, String> callback) {
        this.onSaveCallback = callback;
    }

    public void configureAsRequester(double totalSpent, EarningRecord[] records, int count) {
        pageTitle.setText("Requester Profile");
        firstStatTitle.setText("TOTAL SPENT");
        secondStatTitle.setText("POSTED ERRANDS");
        historyTitle.setText("Spending History");
        amountHead.setText("Spent (RM)");
        totalEarningsLabel.setText(String.format("RM %.2f", totalSpent));
        completedCountLabel.setText(count + (count == 1 ? " Job" : " Jobs"));
        renderHistory(records, count);
    }

    public void setRunnerStats(double totalAmount, int jobCount) {
        totalEarningsLabel.setText(String.format("RM %.2f", totalAmount));
        completedCountLabel.setText(jobCount + (jobCount == 1 ? " Job" : " Jobs"));
    }

    public void updateEarnings(double total, EarningRecord[] records, int count) {
        totalEarningsLabel.setText(String.format("RM %.2f", total));
        completedCountLabel.setText(count + (count == 1 ? " Job" : " Jobs"));
        renderHistory(records, count);
    }

    private void renderHistory(EarningRecord[] records, int count) {
        historyRows.getChildren().clear();
        if (count == 0) {
            Label empty = new Label("No completed errands yet.");
            empty.getStyleClass().add("label-muted");
            historyRows.getChildren().add(empty);
            return;
        }
        for (int i = 0; i < count; i++) {
            EarningRecord r = records[i];
            Label idLabel = new Label(r.getErrandId());
            idLabel.getStyleClass().add("label-rowhead");
            Label amountLabel = new Label("RM " + r.getAmount());
            amountLabel.getStyleClass().add("label-price");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox head = new HBox(8, idLabel, spacer, amountLabel);
            head.setAlignment(Pos.CENTER_LEFT);

            Label taskLabel = new Label(r.getTask());
            taskLabel.setWrapText(true);

            Label routeLabel = new Label(r.getRoute(), HubIcons.icon(HubIcons.MAP_PIN, 12, "#0d9488"));
            routeLabel.setGraphicTextGap(5);
            routeLabel.setWrapText(true);
            routeLabel.getStyleClass().add("meta-text");

            VBox row = new VBox(4, head, taskLabel, routeLabel);
            row.getStyleClass().add(i > 0 ? "profile-history-row-ruled" : "profile-history-row");
            historyRows.getChildren().add(row);
        }
    }

    private VBox createCard() {
        VBox card = new VBox(12);
        card.getStyleClass().add("profile-card");
        return card;
    }

    private VBox createStatCard(Label titleLbl, Label valueLbl, String iconPath, String iconColor) {
        VBox card = createCard();
        titleLbl.getStyleClass().add("profile-stat-title");
        valueLbl.getStyleClass().add("profile-stat-value");
        HBox top = new HBox(8, HubIcons.icon(iconPath, 16, iconColor), titleLbl);
        top.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().addAll(top, valueLbl);
        return card;
    }

    public static class EarningRecord {
        private final String errandId;
        private final String task;
        private final String route;
        private final String amount;

        public EarningRecord(String errandId, String task, String route, String amount) {
            this.errandId = errandId;
            this.task = task;
            this.route = route;
            this.amount = amount;
        }

        public EarningRecord(String errandId, String task, String route, double amount) {
            this(errandId, task, route, String.format("%.2f", amount));
        }

        public String getErrandId() { return errandId; }
        public String getTask() { return task; }
        public String getRoute() { return route; }
        public String getAmount() { return amount; }
    }
}
