package com.strawberryespresso.gui;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.function.BiConsumer;

public class RunnerProfileView extends VBox {

    private final Label pageTitle = new Label("Runner Profile");
    private final ImageView avatarView = new ImageView();
    private final TextField nameField = new TextField();
    private final Label usernameLabel = new Label();
    private final HBox ratingRow = new HBox(8);

    private final Label firstStatTitle = new Label("TOTAL EARNINGS");
    private final Label secondStatTitle = new Label("COMPLETED ERRANDS");
    private final Label totalEarningsLabel = new Label("RM 0.00");
    private final Label completedCountLabel = new Label("0 Jobs");

    private final Label historyTitle = new Label("Earnings History");
    private final TableColumn<EarningRecord, String> amountCol = new TableColumn<>("Earned (RM)");
    private final ObservableList<EarningRecord> historyData = FXCollections.observableArrayList();

    private String currentPhotoPath = null;
    private BiConsumer<String, String> onSaveCallback;

    public RunnerProfileView(String username, String fullName, double rating, String photoPath) {
        this.currentPhotoPath = photoPath;

        setSpacing(18);
        setPadding(new Insets(24, 28, 24, 28));
        getStyleClass().add("content-area");

        // 1. Page Title
        pageTitle.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #183a2d;");

        // 2. Profile Identity Card
        VBox profileCard = createCard();
        HBox topProfileRow = new HBox(20);
        topProfileRow.setAlignment(Pos.CENTER_LEFT);

        // Left: Circular Profile Picture + "Change Photo" button
        VBox photoBox = new VBox(8);
        photoBox.setAlignment(Pos.CENTER);

        avatarView.setFitWidth(80);
        avatarView.setFitHeight(80);
        avatarView.setPreserveRatio(false);
        avatarView.setClip(new Circle(40, 40, 40));
        loadAvatarImage(photoPath);

        StackPane avatarFrame = new StackPane(avatarView);
        avatarFrame.setStyle("-fx-border-color: #183a2d; -fx-border-width: 2; -fx-border-radius: 42; -fx-background-radius: 42;");

        Button changePhotoBtn = new Button("Change Photo");
        changePhotoBtn.setStyle("-fx-font-size: 11px; -fx-background-color: #eef2f0; -fx-text-fill: #183a2d; -fx-cursor: hand;");
        changePhotoBtn.setOnAction(e -> chooseNewPhoto());

        photoBox.getChildren().addAll(avatarFrame, changePhotoBtn);

        // Right: Editable Name, StarRating under Name, and Read-Only Username
        VBox detailsBox = new VBox(8);
        detailsBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(detailsBox, Priority.ALWAYS);

        HBox nameRow = new HBox(10);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        nameField.setText(fullName);
        nameField.setPromptText("Enter display name");
        nameField.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-background-radius: 6;");
        nameField.setPrefWidth(220);

        Button saveBtn = new Button("Save Changes");
        saveBtn.setStyle("-fx-background-color: #183a2d; -fx-text-fill: white; -fx-font-weight: bold; -fx-background-radius: 6; -fx-cursor: hand;");
        saveBtn.setOnAction(e -> saveProfileChanges());

        nameRow.getChildren().addAll(nameField, saveBtn);

        ratingRow.setAlignment(Pos.CENTER_LEFT);
        updateRatingDisplay(rating);

        usernameLabel.setText("Username: @" + username);
        usernameLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #6c757d;");

        detailsBox.getChildren().addAll(nameRow, usernameLabel, ratingRow);
        topProfileRow.getChildren().addAll(photoBox, detailsBox);
        profileCard.getChildren().add(topProfileRow);

        // 3. Stats Row (2 Side-by-Side Cards)
        HBox statsRow = new HBox(16);
        VBox earningsCard = createStatCard(firstStatTitle, totalEarningsLabel, "#183a2d");
        VBox jobsCard = createStatCard(secondStatTitle, completedCountLabel, "#212529");
        HBox.setHgrow(earningsCard, Priority.ALWAYS);
        HBox.setHgrow(jobsCard, Priority.ALWAYS);
        statsRow.getChildren().addAll(earningsCard, jobsCard);

        // 4. History Table Card
        VBox historyCard = createCard();
        VBox.setVgrow(historyCard, Priority.ALWAYS);

        historyTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #212529;");

        TableView<EarningRecord> table = new TableView<>(historyData);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<EarningRecord, String> idCol = new TableColumn<>("Errand ID");
        idCol.setCellValueFactory(new PropertyValueFactory<>("errandId"));

        TableColumn<EarningRecord, String> taskCol = new TableColumn<>("Task");
        taskCol.setCellValueFactory(new PropertyValueFactory<>("task"));

        TableColumn<EarningRecord, String> routeCol = new TableColumn<>("Route");
        routeCol.setCellValueFactory(new PropertyValueFactory<>("route"));

        amountCol.setCellValueFactory(new PropertyValueFactory<>("amount"));

        table.getColumns().addAll(idCol, taskCol, routeCol, amountCol);
        historyCard.getChildren().addAll(historyTitle, table);

        getChildren().addAll(pageTitle, profileCard, statsRow, historyCard);
    }

    private void updateRatingDisplay(double rating) {
        ratingRow.getChildren().clear();

        HBox starBox = new HBox(4);
        starBox.setAlignment(Pos.CENTER_LEFT);

        Image filled = loadResourceImage("/images/star-filled.png");
        Image outline = loadResourceImage("/images/star-outline.png");
        int activeStars = (int) Math.round(rating);

        for (int i = 0; i < 5; i++) {
            boolean active = i < activeStars;
            if (filled != null && outline != null) {
                ImageView starView = new ImageView(active ? filled : outline);
                starView.setFitWidth(18);
                starView.setFitHeight(18);
                starBox.getChildren().add(starView);
            } else {
                Label starGlyph = new Label(active ? "\u2605" : "\u2606");
                starGlyph.setStyle("-fx-font-size: 16px; -fx-text-fill: #d4af37;");
                starBox.getChildren().add(starGlyph);
            }
        }

        Label ratingText = new Label(rating > 0 ? String.format("%.1f stars", rating) : "No ratings yet");
        ratingText.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #495057;");
        ratingRow.getChildren().addAll(starBox, ratingText);
    }

    private void chooseNewPhoto() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Profile Picture");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Image Files", ".png", ".jpg", "*.jpeg")
        );
        File selected = chooser.showOpenDialog(getScene().getWindow());
        if (selected != null) {
            currentPhotoPath = selected.toURI().toString();
            avatarView.setImage(new Image(currentPhotoPath));
        }
    }

    private void saveProfileChanges() {
        String updatedName = nameField.getText().trim();
        if (updatedName.isEmpty()) {
            new Alert(Alert.AlertType.WARNING, "Name cannot be empty.").showAndWait();
            return;
        }
        if (onSaveCallback != null) {
            onSaveCallback.accept(updatedName, currentPhotoPath);
        }
        new Alert(Alert.AlertType.INFORMATION, "Profile updated!").showAndWait();
    }

    private void loadAvatarImage(String photoPath) {
        try {
            if (photoPath != null && !photoPath.isBlank()) {
                avatarView.setImage(new Image(photoPath, true));
                return;
            }
        } catch (Exception ignored) { }
        Image fallback = loadResourceImage("/images/star-filled.png");
        if (fallback != null) {
            avatarView.setImage(fallback);
        }
    }

    private Image loadResourceImage(String resourcePath) {
        try (var in = getClass().getResourceAsStream(resourcePath)) {
            if (in != null) return new Image(in);
        } catch (Exception ignored) { }
        return null;
    }

    public void setOnSaveProfile(BiConsumer<String, String> callback) {
        this.onSaveCallback = callback;
    }

    public void updateEarnings(double totalEarned, ObservableList<EarningRecord> records) {
        totalEarningsLabel.setText(String.format("RM %.2f", totalEarned));
        completedCountLabel.setText(records.size() + (records.size() == 1 ? " Job" : " Jobs"));
        historyData.setAll(records);
    }

    public void configureAsRequester(double totalSpent, ObservableList<EarningRecord> records) {
        pageTitle.setText("Requester Profile");
        firstStatTitle.setText("TOTAL SPENT");
        secondStatTitle.setText("POSTED ERRANDS");
        historyTitle.setText("Errand Payment History");
        amountCol.setText("Spent (RM)");
        totalEarningsLabel.setText(String.format("RM %.2f", totalSpent));
        completedCountLabel.setText(records.size() + (records.size() == 1 ? " Errand" : " Errands"));
        historyData.setAll(records);
    }

    private VBox createCard() {
        VBox card = new VBox(6);
        card.setPadding(new Insets(16, 20, 16, 20));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 10; "
                + "-fx-border-color: #e1e6e4; -fx-border-radius: 10;");
        return card;
    }
    private VBox createStatCard(Label titleLbl, Label valueLabel, String hexColor) {
VBox card = createCard();
titleLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #6c757d;");
valueLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: " + hexColor + ";");
card.getChildren().addAll(titleLbl, valueLabel);
return card;
}
public static class EarningRecord {
private final String errandId, task, route, amount;
public EarningRecord(String errandId, String task, String route, double amount) {
this.errandId = errandId;
this.task = task;
this.route = route;
this.amount = String.format("%.2f", amount);
}
public String getErrandId() { return errandId; }
public String getTask() { return task; }
public String getRoute() { return route; }
public String getAmount() { return amount; }
}
}
