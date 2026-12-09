package com.strawberryespresso.gui;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;

/**
 * Shared JavaFX motion primitives for Campus Errand Hub.
 * Uses GPU-composited opacity and transform transitions only (no layout
 * property animation) with fast ease-out curves suited to an Operate UI.
 */
public final class HubMotion {

    private static final Interpolator EASE_OUT = Interpolator.SPLINE(0.16, 1.0, 0.3, 1.0);

    private HubMotion() {
    }

    /** Subtle 160ms fade + 6px settle for screen and tab switches. */
    public static void enterView(Node node) {
        if (node == null) return;
        node.setOpacity(0.0);
        node.setTranslateY(6.0);

        FadeTransition fade = new FadeTransition(Duration.millis(160), node);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(EASE_OUT);

        TranslateTransition slide = new TranslateTransition(Duration.millis(160), node);
        slide.setFromY(6.0);
        slide.setToY(0.0);
        slide.setInterpolator(EASE_OUT);

        new ParallelTransition(fade, slide).play();
    }

    /** Horizontal 180ms card swap for Login <-> Register. */
    public static void swapCard(Node node, double fromX) {
        if (node == null) return;
        node.setOpacity(0.0);
        node.setTranslateX(fromX);

        FadeTransition fade = new FadeTransition(Duration.millis(180), node);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(EASE_OUT);

        TranslateTransition slide = new TranslateTransition(Duration.millis(180), node);
        slide.setFromX(fromX);
        slide.setToX(0.0);
        slide.setInterpolator(EASE_OUT);

        new ParallelTransition(fade, slide).play();
    }

    /**
     * Staggered cascade for AI-ordered lists (Plan my day, Recommended errands).
     * Capped at 240ms total delay so long lists never feel sluggish.
     */
    public static void staggerIn(Node node, int index) {
        if (node == null) return;
        double delayMs = Math.min(index * 35.0, 240.0);
        node.setOpacity(0.0);
        node.setTranslateY(8.0);

        FadeTransition fade = new FadeTransition(Duration.millis(200), node);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setDelay(Duration.millis(delayMs));
        fade.setInterpolator(EASE_OUT);

        TranslateTransition slide = new TranslateTransition(Duration.millis(200), node);
        slide.setFromY(8.0);
        slide.setToY(0.0);
        slide.setDelay(Duration.millis(delayMs));
        slide.setInterpolator(EASE_OUT);

        new ParallelTransition(fade, slide).play();
    }

    /** Tactile 90ms press-down / release feedback on interactive chips and buttons. */
    public static void addPressFeedback(Node node) {
        if (node == null) return;
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(80), node);
            st.setToX(0.98);
            st.setToY(0.98);
            st.setInterpolator(EASE_OUT);
            st.play();
        });
        node.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(100), node);
            st.setToX(1.0);
            st.setToY(1.0);
            st.setInterpolator(EASE_OUT);
            st.play();
        });
        node.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            if (node.getScaleX() != 1.0) {
                ScaleTransition st = new ScaleTransition(Duration.millis(100), node);
                st.setToX(1.0);
                st.setToY(1.0);
                st.setInterpolator(EASE_OUT);
                st.play();
            }
        });
    }

    /** Gentle continuous pulse on an AI loading indicator while a background Task runs. */
    public static void pulseLoading(Node iconNode) {
        if (iconNode == null) return;
        RotateTransition spin = new RotateTransition(Duration.millis(1800), iconNode);
        spin.setByAngle(360);
        spin.setCycleCount(Animation.INDEFINITE);
        spin.setInterpolator(Interpolator.LINEAR);
        spin.play();
    }
}
