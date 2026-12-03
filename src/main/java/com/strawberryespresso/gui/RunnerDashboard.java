package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.User;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Runner dashboard: browse open errands, manage availability, work
 * through assigned errands (accept / start / complete) and check
 * earnings. All actions go through ErrandHubService.
 */
public class RunnerDashboard {

    private final ErrandHubApp app;
    private final ErrandHubService hub;
    private final User user;
    private final BorderPane root = new BorderPane();
    private final VBox content = new VBox(10);

    public RunnerDashboard(ErrandHubApp app, ErrandHubService hub, User user) {
        this.app = app;
        this.hub = hub;
        this.user = user;
        buildSidebar();
        root.setCenter(new ScrollPane(content));
        content.setPadding(new Insets(16));
        showAssigned();
    }

    public BorderPane getRoot() {
        return root;
    }

    private void buildSidebar() {
        VBox sidebar = new VBox(8);
        sidebar.getStyleClass().add("sidebar");
        Label who = new Label(user.getName() + "\nRunner");
        who.getStyleClass().add("label-section");
        sidebar.getChildren().add(who);

        addItem(sidebar, "My jobs", this::showAssigned);
        addItem(sidebar, "Browse open errands", this::showBrowse);
        addItem(sidebar, "Availability", this::showAvailability);
        addItem(sidebar, "Earnings", this::showEarnings);
        addItem(sidebar, "Switch to Requester", () -> switchRole());
        addItem(sidebar, "Log out", () -> app.showLogin());

        root.setLeft(sidebar);
    }

    private void addItem(VBox sidebar, String text, Runnable action) {
        Button item = new Button(text);
        item.getStyleClass().add("sidebar-item");
        item.setOnAction(e -> action.run());
        sidebar.getChildren().add(item);
    }

    /** Assigned errands with the action the current status permits. */
    private void showAssigned() {
        content.getChildren().clear();
        content.getChildren().add(title("My jobs"));
        Errand[] jobs = hub.myAssignedErrands(user.getUserId());
        if (jobs.length == 0) {
            content.getChildren().add(muted("No assigned errands. Browse open errands to pick one up."));
            return;
        }
        for (Errand e : jobs) {
            content.getChildren().add(jobRow(e));
        }
    }

    /** Open errands, newest first row list, with an Accept button per row. */
    private void showBrowse() {
        content.getChildren().clear();
        content.getChildren().add(title("Browse open errands"));
        Errand[] open = hub.browseOpenErrands();
        if (open.length == 0) {
            content.getChildren().add(muted("Nothing open right now. Check back later."));
            return;
        }
        for (Errand e : open) {
            VBox row = browseRow(e);
            content.getChildren().add(row);
        }
    }

    private void showAvailability() {
        content.getChildren().clear();
        content.getChildren().add(title("Availability"));
        boolean available = ((com.strawberryespresso.model.Runner) user).isAvailable();
        Label state = new Label(available
                ? "You are AVAILABLE - requesters can match you."
                : "You are UNAVAILABLE - you will not be recommended.");
        state.getStyleClass().add(available ? "label-status" : "label-muted");
        Button toggle = new Button(available ? "Set unavailable" : "Set available");
        toggle.setOnAction(e -> {
            hub.setAvailability(user.getUserId(), !available);
            showAvailability();
        });
        content.getChildren().addAll(state, toggle);
    }

    private void showEarnings() {
        content.getChildren().clear();
        content.getChildren().add(title("Earnings"));
        double earnings = hub.myEarnings(user.getUserId());
        Label amount = new Label("Total earned: RM " + String.format("%.2f", earnings));
        amount.getStyleClass().add("label-section");
        Label note = new Label("From completed and paid errands. A detailed report can be generated from the console menu (Runner > earnings report).");
        note.getStyleClass().add("label-muted");
        note.setWrapText(true);
        note.setMaxWidth(500);
        content.getChildren().addAll(amount, note);
    }

    private void switchRole() {
        try {
            User swapped = hub.switchRole(user.getUserId());
            app.showDashboard(swapped);
        } catch (BusinessRuleException ex) {
            DialogUtil.showBusinessRule(ex);
        }
    }

    // --- rows ---------------------------------------------------------------

    /** Assigned job row: Start when Confirmed, Complete when In Progress. */
    private VBox jobRow(Errand e) {
        VBox row = new VBox(4);
        row.getStyleClass().add("errand-row");

        HBox head = new HBox(10);
        Label id = new Label(e.getErrandId());
        id.getStyleClass().add("label-section");
        Label status = new Label(e.getStatus());
        status.getStyleClass().add("label-status");
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-muted");
        head.getChildren().addAll(id, status, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(520);
        Label route = new Label(e.getPickupLocation() + " > " + e.getDropoffLocation()
                + "  by " + e.getDeadline());
        route.getStyleClass().add("label-muted");

        row.getChildren().addAll(head, desc, route);

        HBox actions = new HBox(8);
        String s = e.getStatus();
        if (Errand.STATUS_ACCEPTED.equals(s)) {
            Label waiting = new Label("Waiting for the requester to confirm your acceptance.");
            waiting.getStyleClass().add("label-muted");
            row.getChildren().add(waiting);
        } else if (Errand.STATUS_CONFIRMED.equals(s)) {
            actions.getChildren().add(action("Start errand", ev -> {
                try {
                    hub.startErrand(user.getUserId(), e.getErrandId());
                    showAssigned();
                } catch (ErrandNotFoundException | BusinessRuleException ex) {
                    DialogUtil.showBusinessRule((BusinessRuleException) ex);
                }
            }));
        } else if (Errand.STATUS_IN_PROGRESS.equals(s)) {
            actions.getChildren().add(action("Complete errand", ev -> {
                try {
                    hub.completeErrand(user.getUserId(), e.getErrandId());
                    showAssigned();
                } catch (ErrandNotFoundException | BusinessRuleException ex) {
                    DialogUtil.showBusinessRule((BusinessRuleException) ex);
                }
            }));
        }
        if (!actions.getChildren().isEmpty()) {
            row.getChildren().add(actions);
        }
        return row;
    }

    /** Browse row with an Accept button; hidden for the requester's own errands. */
    private VBox browseRow(Errand e) {
        VBox row = new VBox(4);
        row.getStyleClass().add("errand-row");

        HBox head = new HBox(10);
        Label id = new Label(e.getErrandId());
        id.getStyleClass().add("label-section");
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-muted");
        head.getChildren().addAll(id, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(520);
        Label route = new Label(e.getPickupLocation() + " > " + e.getDropoffLocation()
                + "  by " + e.getDeadline() + "  from " + e.getRequesterId());
        route.getStyleClass().add("label-muted");

        row.getChildren().addAll(head, desc, route);

        Button accept = new Button("Accept");
        accept.setOnAction(ev -> {
            try {
                hub.acceptErrand(user.getUserId(), e.getErrandId());
                showAssigned();
            } catch (ErrandNotFoundException | BusinessRuleException ex) {
                if (ex instanceof ErrandNotFoundException enfe) {
                    DialogUtil.showErrandNotFound(enfe);
                } else {
                    DialogUtil.showBusinessRule((BusinessRuleException) ex);
                }
            }
        });
        row.getChildren().add(accept);
        return row;
    }

    private Button action(String text, javafx.event.EventHandler<javafx.event.ActionEvent> handler) {
        Button b = new Button(text);
        b.setOnAction(handler);
        return b;
    }

    private Label title(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("label-section");
        return l;
    }

    private Label muted(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("label-muted");
        l.setWrapText(true);
        l.setMaxWidth(500);
        return l;
    }
}
