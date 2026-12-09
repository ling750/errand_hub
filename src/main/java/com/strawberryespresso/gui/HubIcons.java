package com.strawberryespresso.gui;

import javafx.scene.Group;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * Zero-dependency crisp vector icon system built on JavaFX {@link SVGPath}.
 * Every icon shares a 24x24 viewBox and consistent 1.75px rounded stroke
 * so icons render sharply at any DPI and inherit theme colours cleanly.
 */
public final class HubIcons {

    public static final String CLIPBOARD_LIST =
            "M9 5H7a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2"
            + " M9 5a2 2 0 0 1 2-2h2a2 2 0 0 1 2 2v0a2 2 0 0 1-2 2h-2a2 2 0 0 1-2-2z"
            + " M9 12h6 M9 16h4";
    public static final String PLUS_CIRCLE =
            "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M8 12h8 M12 8v8";
    public static final String ROUTE =
            "M6 19a3 3 0 1 0 0-6 3 3 0 0 0 0 6z M18 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"
            + " M9 16h3a4 4 0 0 0 0-8h-1a4 4 0 0 1 0-8h4";
    public static final String COMPASS =
            "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z"
            + " M16.24 7.76l-2.12 6.36-6.36 2.12 2.12-6.36 6.36-2.12z";
    public static final String TARGET =
            "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z"
            + " M12 18a6 6 0 1 0 0-12 6 6 0 0 0 0 12z"
            + " M12 14a2 2 0 1 0 0-4 2 2 0 0 0 0 4z";
    public static final String USER =
            "M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"
            + " M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z";
    public static final String ARROW_LEFT_RIGHT =
            "M8 3L4 7l4 4 M4 7h16 M16 21l4-4-4-4 M20 17H4";
    public static final String LOG_OUT =
            "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4 M16 17l5-5-5-5 M21 12H9";

    public static final String PACKAGE =
            "M16.5 9.4l-9-5.19 M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8"
            + "a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"
            + " M3.27 6.96L12 12.01l8.73-5.05 M12 22.08V12";
    public static final String UTENSILS =
            "M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2 M7 2v20"
            + " M21 15V2a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3zm0 0v7";
    public static final String SHOPPING_BAG =
            "M6 2L3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z M3 6h18"
            + " M16 10a4 4 0 0 1-8 0";
    public static final String PRINTER =
            "M6 9V2h12v7 M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"
            + " M6 14h12v8H6z";

    public static final String ZAP =
            "M13 2L3 14h9l-1 8 10-12h-9l1-8z";
    public static final String CLOCK =
            "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M12 6v6l4 2";
    public static final String CHECK_CIRCLE =
            "M22 11.08V12a10 10 0 1 1-5.93-9.14 M22 4L12 14.01l-3-3";
    public static final String X_CIRCLE =
            "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M15 9l-6 6 M9 9l6 6";
    public static final String TRUCK =
            "M1 3h15v13H1z M16 8h4l3 3v5h-7V8z"
            + " M5.5 21a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z"
            + " M18.5 21a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z";

    public static final String MAP_PIN =
            "M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"
            + " M12 13a3 3 0 1 0 0-6 3 3 0 0 0 0 6z";
    public static final String FLAG =
            "M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z M4 22v-7";
    public static final String ARROW_RIGHT =
            "M5 12h14 M12 5l7 7-7 7";
    public static final String CALENDAR =
            "M19 4H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2z"
            + " M16 2v4 M8 2v4 M3 10h18";
    public static final String WALLET =
            "M20 7H4a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2z"
            + " M16 14a1 1 0 1 0 0-2 1 1 0 0 0 0 2z M2 10h20";
    public static final String MESSAGE_SQUARE =
            "M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z";
    public static final String STAR =
            "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z";
    public static final String TRASH =
            "M3 6h18 M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"
            + " M10 11v6 M14 11v6";
    public static final String BAR_CHART =
            "M18 20V10 M12 20V4 M6 20v-6";
    public static final String FILE_TEXT =
            "M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"
            + " M14 2v6h6 M16 13H8 M16 17H8 M10 9H8";

    public static final String EYE =
            "M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"
            + " M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z";
    public static final String EYE_OFF =
            "M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94"
            + " M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19"
            + " M14.12 14.12a3 3 0 1 1-4.24-4.24 M1 1l22 22";

    public static final String WALK =
            "M13 4a2 2 0 1 0 0-4 2 2 0 0 0 0 4z M10 7l-3 5 3 2-1 8 M10 7l4 2 3 3 M14 14l2 8";
    public static final String BIKE =
            "M5.5 21a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7z"
            + " M18.5 21a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7z"
            + " M15 6a1 1 0 1 0 0-2 1 1 0 0 0 0 2z M12 17.5V14l-3-3 4-3 2 3h2";
    public static final String CAR =
            "M5 17H3v-5l2-5h14l2 5v5h-2 M5 17a2 2 0 1 0 4 0 M15 17a2 2 0 1 0 4 0 M9 17h6 M3 12h18";

    public static final String CHEVRON_UP = "M18 15l-6-6-6 6";
    public static final String CHEVRON_DOWN = "M6 9l6 6 6-6";
    public static final String CHEVRON_LEFT = "M15 18l-6-6 6-6";
    public static final String CHEVRON_RIGHT = "M9 18l6-6-6-6";
    public static final String SEARCH =
            "M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16z M21 21l-4.35-4.35";
    public static final String ALERT_TRIANGLE =
            "M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"
            + " M12 9v4 M12 17h.01";
    public static final String CAMERA =
            "M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"
            + " M12 17a4 4 0 1 0 0-8 4 4 0 0 0 0 8z";
    public static final String ZOOM_IN =
            "M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16z M21 21l-4.35-4.35 M11 8v6 M8 11h6";
    public static final String SEND =
            "M22 2L11 13 M22 2l-7 20-4-9-9-4 20-7z";
    public static final String CPU =
            "M18 4H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2z"
            + " M9 9h6v6H9z M9 1v3 M15 1v3 M9 20v3 M15 20v3 M20 9h3 M20 14h3 M1 9h3 M1 14h3";

    private HubIcons() {
    }

    /** Builds a crisp stroked icon sized to {@code size}x{@code size} px. */
    public static StackPane icon(String pathData, double size, String colorHex) {
        SVGPath svg = new SVGPath();
        svg.setContent(pathData);
        svg.setFill(Color.TRANSPARENT);
        svg.setStroke(Color.web(colorHex));
        svg.setStrokeWidth(1.8);
        svg.setStrokeLineCap(StrokeLineCap.ROUND);
        svg.setStrokeLineJoin(StrokeLineJoin.ROUND);

        double scale = size / 24.0;
        svg.setScaleX(scale);
        svg.setScaleY(scale);

        Group group = new Group(svg);
        StackPane box = new StackPane(group);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setMouseTransparent(true);
        return box;
    }

    /** Maps an errand category string to a matching vector icon. */
    public static StackPane forCategory(String category, double size, String colorHex) {
        String c = category == null ? "" : category.toLowerCase();
        String path;
        if (c.contains("food") || c.contains("lunch") || c.contains("drink") || c.contains("tea")) {
            path = UTENSILS;
        } else if (c.contains("grocer") || c.contains("shop")) {
            path = SHOPPING_BAG;
        } else if (c.contains("print") || c.contains("doc")) {
            path = PRINTER;
        } else {
            path = PACKAGE;
        }
        return icon(path, size, colorHex);
    }

    /** Maps a travel mode ("Walking" / "Cycling" / "Driving") to its icon. */
    public static StackPane forTravelMode(String mode, double size, String colorHex) {
        String m = mode == null ? "" : mode.toLowerCase();
        if (m.contains("cycl") || m.contains("bike")) {
            return icon(BIKE, size, colorHex);
        }
        if (m.contains("driv") || m.contains("car")) {
            return icon(CAR, size, colorHex);
        }
        return icon(WALK, size, colorHex);
    }

    /** Maps an errand status to a semantic icon. */
    public static StackPane forStatus(String status, double size, String colorHex) {
        if ("Completed".equals(status)) return icon(CHECK_CIRCLE, size, colorHex);
        if ("Accepted".equals(status)) return icon(TRUCK, size, colorHex);
        if ("Cancelled".equals(status)) return icon(X_CIRCLE, size, colorHex);
        return icon(CLOCK, size, colorHex);
    }
}
