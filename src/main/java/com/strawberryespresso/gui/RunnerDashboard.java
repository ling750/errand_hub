package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.PlannerSchedule;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.User;

import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Runner dashboard: browse open errands, manage availability, work
 * through assigned errands (accept / start / complete), plan the day's
 * route and check earnings. All actions go through ErrandHubService.
 */
public class RunnerDashboard {

    private final ErrandHubApp app;
    private final ErrandHubService hub;
    private final User user;
    private final BorderPane root = new BorderPane();
    private final VBox content = new VBox(12);
    private Task<Void> runningTask; // only one AI call at a time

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
        addItem(sidebar, "Plan my day", this::runPlanner);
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

    /**
     * Runner's route planner: organises accepted (not yet completed) jobs
     * into one sensible order. Runs in a background Task because the AI
     * HTTP call can take seconds; the deterministic fallback result shows
     * the same way when AI is offline.
     */
    private void runPlanner() {
        if (runningTask != null && runningTask.isRunning()) {
            return;
        }
        content.getChildren().clear();
        content.getChildren().add(title("Plan my day"));
        Label working = new Label("Planning your route...");
        working.getStyleClass().add("label-muted");
        content.getChildren().add(working);

        String runnerId = user.getUserId();
        runningTask = new Task<>() {
            @Override
            protected Void call() {
                final PlannerSchedule plan = hub.planMyRunJobs(runnerId);
                javafx.application.Platform.runLater(() -> renderPlan(plan));
                return null;
            }
        };
        new Thread(runningTask).start();
    }

    /** Renders the cross-checked route on the UI thread. */
    private void renderPlan(PlannerSchedule plan) {
        content.getChildren().clear();
        content.getChildren().add(title("Plan my day"));
        if (plan.getErrandCount() == 0) {
            content.getChildren().add(muted("No active jobs to plan. Accept an errand first - "
                    + " browse open errands to pick one up."));
            return;
        }
        if (plan.getAiSummary() == null) {
            content.getChildren().add(muted("AI offline - ordered by deadline (deterministic fallback)."));
        } else {
            Label summary = new Label("AI reasoning: " + plan.getAiSummary());
            summary.setWrapText(true);
            summary.setMaxWidth(512);
            content.getChildren().add(summary);
        }
        for (int i = 0; i < plan.getErrandCount(); i++) {
            String conflict = i < plan.getConflictCount() ? plan.getConflictFlags()[i] : null;
            Label row = new Label((i + 1) + ". " + plan.getOrderedErrandIds()[i]
                    + "  (~" + durationText(plan.getEstimatedHours()[i]) + ")"
                    + (conflict == null ? "" : "  [!] " + conflict));
            row.getStyleClass().add(conflict == null ? "label" : "label-danger");
            content.getChildren().add(row);
        }
        if (plan.getConflictCount() == 0) {
            Label ok = new Label("No deadline conflicts detected.");
            ok.getStyleClass().add("label-status");
            content.getChildren().add(ok);
        }
    }

    /** Estimate as "1 h 15 min" / "45 min" (PlannerSchedule stores hours internally). */
    private static String durationText(double hours) {
        long totalMinutes = Math.round(hours * 60.0);
        long h = totalMinutes / 60;
        long m = totalMinutes % 60;
        if (h == 0) {
            return m + " min";
        }
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }

    /** Open errands, newest first row list, with an Accept button per row. */
    private void showBrowse() {
        content.getChildren().clear();
        content.getChildren().add(title("Browse open errands"));
        Errand[] open = hub.browseOpenErrands();
        // a runner can't accept their own errands, so don't show them here
        int n = 0;
        for (int i = 0; i < open.length; i++) {
            if (!user.getUserId().equals(open[i].getRequesterId())) n++;
        }
        Errand[] browsable = new Errand[n];
        int k = 0;
        for (int i = 0; i < open.length; i++) {
            if (!user.getUserId().equals(open[i].getRequesterId())) browsable[k++] = open[i];
        }
        if (browsable.length == 0) {
            content.getChildren().add(muted("Nothing open right now. Check back later."));
            return;
        }
        for (Errand e : browsable) {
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
        note.setMaxWidth(512);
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
    /** One of the runner's jobs as a card: id, badge, price, meta dots, action. */
    private VBox jobRow(Errand e) {
        VBox row = new VBox(8);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        Label id = new Label(e.getErrandId());
        id.getStyleClass().add("label-rowhead");
        Label badge = statusBadge(e.getStatus());
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, badge, spacer, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(512);

        row.getChildren().addAll(head, desc, metaRow(e));

        HBox actions = new HBox(8);
        String s = e.getStatus();
        if (Errand.STATUS_ACCEPTED.equals(s)) {
            actions.getChildren().add(action("Mark completed", ev -> {
                try {
                    hub.completeErrand(user.getUserId(), e.getErrandId());
                    showAssigned();
                } catch (ErrandNotFoundException | BusinessRuleException ex) {
                    DialogUtil.showBusinessRule((BusinessRuleException) ex);
                }
            }));
        } else if (Errand.STATUS_COMPLETED.equals(s)) {
            // show the payment state and any rating the requester left
            boolean recorded = hub.isPaymentRecorded(e.getErrandId());
            if (!recorded) {
                actions.getChildren().add(muted("Completed - waiting for payment (RM "
                        + String.format("%.2f", e.getPayment()) + ")."));
            } else {
                boolean paid = hub.isPaymentMarkedPaid(e.getErrandId());
                actions.getChildren().add(muted(paid
                        ? "Paid (RM " + String.format("%.2f", e.getPayment()) + ") - earnings updated."
                        : "Payment recorded (RM " + String.format("%.2f", e.getPayment()) + "), not marked paid yet."));
            }
            if (hub.isRated(e.getErrandId())) {
                actions.getChildren().add(action("See rating", ev -> showRatingDialog(e)));
            }
        }
        if (!actions.getChildren().isEmpty()) {
            row.getChildren().add(actions);
        }
        return row;
    }

    /** Shows the requester's rating (stars + comment) for one of the runner's jobs. */
    private void showRatingDialog(Errand e) {
        Rating r = hub.ratingFor(e.getErrandId());
        if (r == null) {
            return;
        }
        javafx.scene.control.Alert dialog = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.INFORMATION);
        dialog.setTitle("Rating for " + e.getErrandId());
        dialog.setHeaderText(r.getStars() + " / 5 stars from " + e.getRequesterId());
        dialog.setContentText(r.getComment() == null || r.getComment().isEmpty()
                ? "(no comment)" : r.getComment());
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        dialog.showAndWait();
    }

    /** Browse card with an Accept button; hidden for the requester's own errands. */
    private VBox browseRow(Errand e) {
        VBox row = new VBox(8);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        Label id = new Label(e.getErrandId());
        id.getStyleClass().add("label-rowhead");
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, spacer, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(512);

        row.getChildren().addAll(head, desc, metaRow(e));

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

    /** Worded status badge; the colour always comes with the word. */
    private Label statusBadge(String status) {
        Label badge = new Label(status);
        badge.getStyleClass().addAll("badge",
                Errand.STATUS_PENDING.equals(status) ? "badge-pending"
                : Errand.STATUS_ACCEPTED.equals(status) ? "badge-accepted"
                : "badge-completed");
        return badge;
    }

    /** Route / deadline / requester as dot + text meta items in one row. */
    private HBox metaRow(Errand e) {
        HBox meta = new HBox(16);
        meta.getChildren().add(metaItem(e.getPickupLocation() + " > " + e.getDropoffLocation(), ""));
        meta.getChildren().add(metaItem(e.getDeadline(), "meta-dot-peach"));
        meta.getChildren().add(metaItem(e.getRequesterId(), "meta-dot-saffron"));
        return meta;
    }

    private HBox metaItem(String text, String dotStyle) {
        HBox item = new HBox(6);
        Region dot = new Region();
        dot.getStyleClass().add("meta-dot");
        if (!dotStyle.isEmpty()) {
            dot.getStyleClass().add(dotStyle);
        }
        Label label = new Label(text);
        label.getStyleClass().add("meta-text");
        item.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        item.getChildren().addAll(dot, label);
        return item;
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
        l.setMaxWidth(512);
        return l;
    }
}
