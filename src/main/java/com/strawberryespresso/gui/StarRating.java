package com.strawberryespresso.gui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;

/**
 * Interactive 1-5 star rating: the stars up to the picked one are filled
 * (or previewed while hovering), the rest are outlined. Clicking a star
 * commits that rating; clicking the currently-picked star clears the
 * pick. Uses the star icons from resources, falling back to text glyphs
 * if the files are missing.
 */
public class StarRating extends HBox {

    private static final int MAX_STARS = 5;
    private static final double ICON_SIZE = 28;

    private final Node[] stars = new Node[MAX_STARS];
    private final Image filled;
    private final Image outline;

    private int picked = 0;
    private int hovered = 0;

    /** Receives the new rating (0 = cleared) whenever the user clicks. */
    private final java.util.function.IntConsumer onPick;

    public StarRating(java.util.function.IntConsumer onPick) {
        this.onPick = onPick;
        this.filled = loadImage("/images/star.png");          // yellow filled
        this.outline = loadImage("/images/star-outline.png"); // regular outline
        setSpacing(4);
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("star-rating");
        buildStars();
        render();
    }

    /** Current rating, 0 when nothing picked. */
    public int getRating() {
        return picked;
    }

    private Image loadImage(String resource) {
        try (java.io.InputStream in = getClass().getResourceAsStream(resource)) {
            if (in != null) return new Image(in);
        } catch (Exception ignored) {
        }
        return null;
    }

    private void buildStars() {
        for (int i = 0; i < MAX_STARS; i++) {
            final int rating = i + 1;
            Node star = (filled != null && outline != null)
                    ? buildIconStar()
                    : buildTextStar();
            star.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
                hovered = rating;
                render();
            });
            star.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
                hovered = 0;
                render();
            });
            star.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
                picked = (picked == rating) ? 0 : rating;
                render();
                notifyPick();
            });
            stars[i] = star;
            getChildren().add(star);
        }
    }

    private ImageView buildIconStar() {
        ImageView view = new ImageView();
        view.setFitWidth(ICON_SIZE);
        view.setFitHeight(ICON_SIZE);
        return view;
    }

    /** Glyph fallback when the icon files cannot be loaded. */
    private Label buildTextStar() {
        Label label = new Label();
        label.getStyleClass().add("star-glyph");
        label.setMinWidth(ICON_SIZE);
        label.setAlignment(Pos.CENTER);
        return label;
    }

    private void render() {
        int shown = (hovered > 0) ? hovered : picked;
        for (int i = 0; i < MAX_STARS; i++) {
            boolean active = i < shown;
            if (stars[i] instanceof ImageView) {
                ((ImageView) stars[i]).setImage(active ? filled : outline);
            } else if (stars[i] instanceof Label) {
                ((Label) stars[i]).setText(active ? "\u2605" : "\u2606");
            }
            stars[i].setAccessibleText((i + 1) + " star" + (active ? " active" : ""));
        }
    }

    private void notifyPick() {
        if (onPick != null) {
            onPick.accept(picked);
        }
    }

    /**
     * Read-only star display for showing an existing rating: outline
     * stars with the first n filled, no click/hover behaviour. Falls back
     * to text glyphs when the icon files are unavailable.
     */
    public static HBox displayFor(int rating) {
        return displayFor(rating, ICON_SIZE);
    }

    /** Same display with a custom star size (e.g. small 14px row stars). */
    public static HBox displayFor(int rating, double size) {
        Image filled = loadStaticImage("/images/star.png");
        Image outline = loadStaticImage("/images/star-outline.png");
        HBox row = new HBox(2);
        row.getStyleClass().add("star-rating");
        row.setAccessibleText(rating + " of " + MAX_STARS + " stars");
        for (int i = 0; i < MAX_STARS; i++) {
            boolean active = i < rating;
            Node star;
            if (filled != null && outline != null) {
                ImageView view = new ImageView(active ? filled : outline);
                view.setFitWidth(size);
                view.setFitHeight(size);
                star = view;
            } else {
                Label label = new Label(active ? "\u2605" : "\u2606");
                label.getStyleClass().add("star-glyph");
                label.setMinWidth(size);
                label.setAlignment(Pos.CENTER);
                star = label;
            }
            star.setMouseTransparent(true);
            row.getChildren().add(star);
        }
        return row;
    }

    private static Image loadStaticImage(String resource) {
        try (java.io.InputStream in = StarRating.class.getResourceAsStream(resource)) {
            if (in != null) return new Image(in);
        } catch (Exception ignored) {
        }
        return null;
    }
}
