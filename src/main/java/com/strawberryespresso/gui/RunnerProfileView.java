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
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.List;
import java.util.function.BiConsumer;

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
    private final TableView<EarningRecord> table = new TableView<>();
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

        // Left: Borderless Circular PFP or 2-Letter Initials + "Change Photo" button
        VBox photoBox = new VBox(8);
        photoBox.setAlignment(Pos.CENTER);

        avatarCircle.setFill(Color.web("#183a2d"));
        initialsLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: white;");
        avatarContainer.getChildren().addAll(avatarCircle, initialsLabel);
        avatarContainer.setPrefSize(80, 80);
        avatarContainer.setMaxSize(80, 80);

        loadAvatarImage(photoPath, fullName);

        Button changePhotoBtn = new Button("Change Photo");
        changePhotoBtn.setStyle("-fx-font-size: 11px; -fx-background-color: #eef2f6; -fx-text-fill: #183a2d; -fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 5 10;");
        changePhotoBtn.setOnAction(e -> chooseNewPhoto());

        photoBox.getChildren().addAll(avatarContainer, changePhotoBtn);

        // Right: Editable Name, Username, and Star Rating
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
        saveBtn.setStyle("-fx-background-color: #183a2d; -fx-text-fill: white; -fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 7 14;");
        saveBtn.setOnAction(e -> saveProfileChanges());

        nameRow.getChildren().addAll(nameField, saveBtn);

        ratingRow.setAlignment(Pos.CENTER_LEFT);
        updateRatingDisplay(rating);

        usernameLabel.setText("Username: @" + username);
        usernameLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748b;");

        detailsBox.getChildren().addAll(nameRow, usernameLabel, ratingRow);
        topProfileRow.getChildren().addAll(photoBox, detailsBox);
        profileCard.getChildren().add(topProfileRow);

        // 3. Stats Row (2 Side-By-Side Cards)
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

        table.setItems(historyData);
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
                starGlyph.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #d4af37;");
                starBox.getChildren().add(starGlyph);
            }
        }

        Label ratingText = new Label(rating > 0 ? String.format("%.1f stars", rating) : "No ratings yet");
        ratingText.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #495057;");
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

                // Auto-save immediately so no "Save Changes" click is needed
                if (onSaveCallback != null && !currentName.isEmpty()) {
                    onSaveCallback.accept(currentName, currentPhotoPath);
                }
            });
        }
    }

    private void saveProfileChanges() {
        String updatedName = nameField.getText().trim();
        if (updatedName.isEmpty()) {
            new Alert(Alert.AlertType.WARNING, "Name cannot be empty.").showAndWait();
            return;
        }
        loadAvatarImage(currentPhotoPath, updatedName);

        if (onSaveCallback != null) {
            onSaveCallback.accept(updatedName, currentPhotoPath);
        }
        new Alert(Alert.AlertType.INFORMATION, "Profile updated!").showAndWait();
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

        avatarCircle.setFill(Color.web("#183a2d"));
        initialsLabel.setText(extractInitials(fullName));
        initialsLabel.setVisible(true);
    }

    private String extractInitials(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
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

   public void configureAsRequester(double totalSpent, ObservableList<EarningRecord> records) {
        pageTitle.setText("Requester Profile");
        firstStatTitle.setText("TOTAL SPENT");
        secondStatTitle.setText("POSTED ERRANDS");
        historyTitle.setText("Spending History");
        amountCol.setText("Spent (RM)");
        totalEarningsLabel.setText(String.format("RM %.2f", totalSpent));
        completedCountLabel.setText(records.size() + (records.size() == 1 ? " Job" : " Jobs"));
        historyData.setAll(records);
    }
   
public void setRunnerStats(double totalAmount, int jobCount) {
        totalEarningsLabel.setText(String.format("RM %.2f", totalAmount));
        completedCountLabel.setText(jobCount + (jobCount == 1 ? " Job" : " Jobs"));
    }

    public void setHistory(ObservableList<EarningRecord> records) {
        historyData.setAll(records);
    }
    
    public void updateEarnings(double total, ObservableList<EarningRecord> records) {
        totalEarningsLabel.setText(String.format("RM %.2f", total));
        completedCountLabel.setText(records.size() + (records.size() == 1 ? " Job" : " Jobs"));
        historyData.setAll(records);
    }
    
private VBox createCard() {
VBox card = new VBox(12);
card.setPadding(new Insets(18));
card.setStyle("-fx-background-color: white; -fx-background-radius: 12; -fx-border-color: #e2e8f0; -fx-border-radius: 12;");
return card;
}
private VBox createStatCard(Label titleLbl, Label valueLbl, String valueColor) {
VBox card = createCard();
titleLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #64748b;");
valueLbl.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: " + valueColor + ";");
card.getChildren().addAll(titleLbl, valueLbl);
return card;
}
private Image loadResourceImage(String resourcePath) {
try (var in = getClass().getResourceAsStream(resourcePath)) {
if (in != null) return new Image(in);
} catch (Exception ignored) {
}
return null;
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