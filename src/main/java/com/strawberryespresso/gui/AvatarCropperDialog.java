package com.strawberryespresso.gui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.function.Consumer;

public class AvatarCropperDialog {

    public static void show(Window owner, File rawImageFile, String saveDir, Consumer<String> onSavedUri) {
        Stage dialog = new Stage();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Crop Profile Picture");

        Image rawImage = loadAnyImage(rawImageFile);
        if (rawImage == null || rawImage.getWidth() <= 0 || rawImage.getHeight() <= 0) {
            new Alert(Alert.AlertType.ERROR, "Could not read this image file. Try another PNG/JPG screenshot.").showAndWait();
            return;
        }

        ImageView imageView = new ImageView(rawImage);
        imageView.setPreserveRatio(true);

        double cropSize = 220.0;
        if (rawImage.getWidth() < rawImage.getHeight()) {
            imageView.setFitWidth(cropSize);
        } else {
            imageView.setFitHeight(cropSize);
        }

        StackPane cropArea = new StackPane(imageView);
        cropArea.setPrefSize(cropSize, cropSize);
        cropArea.setMaxSize(cropSize, cropSize);
        cropArea.setClip(new Circle(cropSize / 2.0, cropSize / 2.0, cropSize / 2.0));
        cropArea.setStyle("-fx-background-color: #1e293b;");

        final double[] dragAnchor = new double[2];
        imageView.setOnMousePressed(e -> {
            dragAnchor[0] = e.getSceneX() - imageView.getTranslateX();
            dragAnchor[1] = e.getSceneY() - imageView.getTranslateY();
        });
        imageView.setOnMouseDragged(e -> {
            imageView.setTranslateX(e.getSceneX() - dragAnchor[0]);
            imageView.setTranslateY(e.getSceneY() - dragAnchor[1]);
        });

        Slider zoomSlider = new Slider(1.0, 3.5, 1.0);
        zoomSlider.setPrefWidth(220);
        imageView.scaleXProperty().bind(zoomSlider.valueProperty());
        imageView.scaleYProperty().bind(zoomSlider.valueProperty());

        Button cancelBtn = new Button("Cancel");
        cancelBtn.setStyle("-fx-background-color: #e2e8f0; -fx-text-fill: #334155; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 6;");
        cancelBtn.setOnAction(e -> dialog.close());

        Button applyBtn = new Button("Apply Photo");
        applyBtn.setStyle("-fx-background-color: #183a2d; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 6;");
        applyBtn.setOnAction(e -> {
            try {
                SnapshotParameters params = new SnapshotParameters();
                params.setFill(Color.TRANSPARENT);
                WritableImage fxSnap = cropArea.snapshot(params, null);

                int w = (int) fxSnap.getWidth();
                int h = (int) fxSnap.getHeight();
                BufferedImage bImg = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                PixelReader pr = fxSnap.getPixelReader();
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        bImg.setRGB(x, y, pr.getArgb(x, y));
                    }
                }

                File dir = new File(saveDir);
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                File outFile = new File(dir, "avatar_" + System.currentTimeMillis() + ".png");
                ImageIO.write(bImg, "png", outFile);

                dialog.close();
                onSavedUri.accept(outFile.toURI().toString());
            } catch (Exception ex) {
                ex.printStackTrace();
                new Alert(Alert.AlertType.ERROR, "Failed to save cropped photo: " + ex.getMessage()).showAndWait();
            }
        });

        HBox btnRow = new HBox(10, cancelBtn, applyBtn);
        btnRow.setAlignment(Pos.CENTER);

        Label hintLabel = new Label("Drag photo to center • Slide to zoom");
        hintLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748b;");

        VBox layout = new VBox(14, hintLabel, cropArea, zoomSlider, btnRow);
        layout.setAlignment(Pos.CENTER);
        layout.setPadding(new Insets(20));
        layout.setStyle("-fx-background-color: white;");

        dialog.setScene(new Scene(layout));
        dialog.showAndWait();
    }

    private static Image loadAnyImage(File file) {
        try {
            BufferedImage buf = ImageIO.read(file);
            if (buf != null && buf.getWidth() > 0 && buf.getHeight() > 0) {
                WritableImage converted = new WritableImage(buf.getWidth(), buf.getHeight());
                var pw = converted.getPixelWriter();
                for (int y = 0; y < buf.getHeight(); y++) {
                    for (int x = 0; x < buf.getWidth(); x++) {
                        pw.setArgb(x, y, buf.getRGB(x, y));
                    }
                }
                return converted;
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        try {
            Image fxImg = new Image(file.toURI().toString());
            if (!fxImg.isError() && fxImg.getWidth() > 0) {
                return fxImg;
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        return null;
    }
}
