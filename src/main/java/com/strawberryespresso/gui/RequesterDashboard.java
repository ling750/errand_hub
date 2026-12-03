package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.MatchResult;
import com.strawberryespresso.model.PlannerSchedule;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.User;

import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Requester dashboard: post errands, run the AI Planner, review
 * recommended runners, confirm acceptances, pay and rate runners.
 * Every action goes through ErrandHubService; the two AI calls run in
 * background Tasks so the window never freezes.
 */
public class RequesterDashboard {

    private final ErrandHubApp app;
    private final ErrandHubService hub;
    private final User user;
    private final BorderPane root = new BorderPane();
    private final VBox content = new VBox(10);
    private Task<Void> runningTask; // only one AI call at a time

    public RequesterDashboard(ErrandHubApp app, ErrandHubService hub, User user) {
        this.app = app;
        this.hub = hub;
        this.user = user;
        buildSidebar();
        root.setCenter(new ScrollPane(content));
        content.setPadding(new Insets(16));
        showMyErrands();
    }

    public BorderPane getRoot() {
        return root;
    }

    /** Left navigation; every item is wired to a real screen. */
    private void buildSidebar() {
        VBox sidebar = new VBox(8);
        sidebar.getStyleClass().add("sidebar");
        Label who = new Label(user.getName() + "\nRequester");
        who.getStyleClass().add("label-section");
        sidebar.getChildren().add(who);

        addItem(sidebar, "My errands", this::showMyErrands);
        addItem(sidebar, "Post errands", this::showPostForm);
        addItem(sidebar, "Plan my errands", this::runPlanner);
        addItem(sidebar, "Recommended runners", this::showRecommend);
        addItem(sidebar, "Switch to Runner", () -> switchRole());
        addItem(sidebar, "Log out", () -> app.showLogin());

        root.setLeft(sidebar);
    }

    private void addItem(VBox sidebar, String text, Runnable action) {
        Button item = new Button(text);
        item.getStyleClass().add("sidebar-item");
        item.setOnAction(e -> action.run());
        sidebar.getChildren().add(item);
    }

    /** Lists the requester's errands as rows; actions are gated by status. */
    private void showMyErrands() {
        content.getChildren().clear();
        content.getChildren().add(sectionTitle("My errands"));
        Errand[] errands = hub.myPostedErrands(user.getUserId());
        if (errands.length == 0) {
            content.getChildren().add(muted("Nothing posted yet. Use \"Post errands\" to create your first one."));
            return;
        }
        for (Errand e : errands) {
            content.getChildren().add(errandRow(e, true));
        }
    }

    /**
     * Multi-errand entry form: rows of errands to post in one batch.
     * Rows are kept in plain parallel arrays (course rule: no Collections);
     * posting submits every complete row, reporting per-row results.
     */
    private void showPostForm() {
        content.getChildren().clear();
        content.getChildren().add(sectionTitle("Post errands"));
        Label hint = muted("Add as many errands as you need, then post them together. "
                + "The Planner can organise them into one trip afterwards.");
        content.getChildren().add(hint);

        final int MAX_ROWS = 10;
        final VBox rowsBox = new VBox(6);
        final ErrandEntryRow[] rows = new ErrandEntryRow[MAX_ROWS];
        final int[] rowCount = {0};
        final Label[] postedSummary = {null};

        final Runnable render = () -> {
            rowsBox.getChildren().clear();
            for (int i = 0; i < rowCount[0]; i++) {
                rowsBox.getChildren().add(rows[i].root);
            }
        };
        final Runnable addRow = () -> {
            if (rowCount[0] >= MAX_ROWS) {
                return;
            }
            final int index = rowCount[0];
            rows[index] = new ErrandEntryRow(index + 1, () -> {
                // remove this row and shift the rest left
                for (int j = index; j < rowCount[0] - 1; j++) {
                    rows[j] = rows[j + 1];
                    rows[j].renumber(j + 1);
                }
                rows[rowCount[0] - 1] = null;
                rowCount[0]--;
                render.run();
            });
            rowCount[0]++;
            render.run();
        };

        addRow.run(); // always start with one row

        Button add = new Button("Add another errand");
        add.getStyleClass().add("button-quiet");
        add.setOnAction(ev -> addRow.run());

        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);

        Button post = new Button("Post all errands");
        post.setOnAction(ev -> {
            String[] failures = new String[rowCount[0]];
            int failureCount = 0;
            int okCount = 0;
            for (int i = 0; i < rowCount[0]; i++) {
                try {
                    hub.createErrand(user.getUserId(), rows[i].category.getText().trim(),
                            rows[i].description.getText().trim(), rows[i].pickupValue[0],
                            rows[i].dropoffValue[0], rows[i].deadline.getText().trim(),
                            rows[i].parsePayment());
                    okCount++;
                } catch (InvalidInputException | BusinessRuleException ex) {
                    failures[failureCount++] = "Row " + (i + 1) + ": " + ex.getMessage();
                }
            }
            StringBuilder summary = new StringBuilder();
            summary.append(okCount == 0 ? "Nothing posted." : "Posted " + okCount + " errand(s).");
            if (failureCount > 0) {
                summary.append(" Fix these and post again:");
                for (int i = 0; i < failureCount; i++) {
                    summary.append("\n").append(failures[i]);
                }
            } else if (okCount > 1) {
                summary.append(" Run the Planner to organise them into one schedule.");
            }
            error.setText(summary.toString());
            error.setManaged(true);
            if (okCount > 0 && failureCount == 0) {
                showMyErrands();
            }
        });

        content.getChildren().addAll(rowsBox, add, error, post);
    }

    /** One editable row of the batch-entry form; fields are package-visible to the owner. */
    private static final class ErrandEntryRow {
        final VBox root = new VBox(4);
        final TextField category = new TextField();
        final TextField description = new TextField();
        final TextField deadline = new TextField();
        final TextField payment = new TextField();
        final String[] pickupValue = {null};
        final String[] dropoffValue = {null};
        private final Label number;
        private final Runnable onRemove;

        ErrandEntryRow(int index, Runnable onRemove) {
            this.onRemove = onRemove;
            this.number = new Label("Errand " + index);
            number.getStyleClass().add("label-muted");

            category.setPromptText("Category (e.g. Parcel pickup)");
            category.getStyleClass().add("field");
            description.setPromptText("Description, e.g. Collect parcel at UM Central, deliver to KK12");
            description.getStyleClass().add("field");
            description.setPrefWidth(420);
            deadline.setPromptText("Deadline (yyyy-MM-dd HH:mm)");
            deadline.getStyleClass().add("field");
            payment.setPromptText("Payment (RM 0-500)");
            payment.getStyleClass().add("field");
            javafx.scene.control.MenuButton pickup = Picker.landmarkPicker("Pickup location",
                    value -> pickupValue[0] = value);
            javafx.scene.control.MenuButton dropoff = Picker.landmarkPicker("Drop-off location",
                    value -> dropoffValue[0] = value);

            Button remove = new Button("Remove");
            remove.getStyleClass().add("button-quiet");
            remove.setOnAction(ev -> onRemove.run());

            root.getStyleClass().add("errand-row");
            root.getChildren().addAll(number, category, description, pickup, dropoff,
                    deadline, payment, remove);
        }

        /** Updates the label after rows shift left on removal. */
        void renumber(int index) {
            number.setText("Errand " + index);
        }

        /** Parses the payment field; -1 lets the facade reject it with its message. */
        double parsePayment() {
            try {
                return Double.parseDouble(payment.getText().trim());
            } catch (NumberFormatException ex) {
                return -1;
            }
        }
    }

    /**
     * Runs the Intelligent Errand Planner in a background Task (the AI
     * HTTP call can take seconds); the deterministic fallback result is
     * displayed the same way when AI is offline.
     */
    private void runPlanner() {
        if (runningTask != null && runningTask.isRunning()) {
            return;
        }
        content.getChildren().clear();
        content.getChildren().add(sectionTitle("Plan my errands"));
        Label working = new Label("Planning...");
        working.getStyleClass().add("label-muted");
        content.getChildren().add(working);

        String requesterId = user.getUserId();
        runningTask = new Task<>() {
            @Override
            protected Void call() {
                final PlannerSchedule plan = hub.planMyErrands(requesterId);
                javafx.application.Platform.runLater(() -> renderPlan(plan));
                return null;
            }
        };
        new Thread(runningTask).start();
    }

    /** Renders the cross-checked planner result on the UI thread. */
    private void renderPlan(PlannerSchedule plan) {
        content.getChildren().clear();
        content.getChildren().add(sectionTitle("Plan my errands"));
        if (plan.getErrandCount() == 0) {
            content.getChildren().add(muted("No open errands to plan. Post an errand first."));
            return;
        }
        if (plan.getAiSummary() == null) {
            content.getChildren().add(muted("AI offline - ordered by deadline (deterministic fallback)."));
        } else {
            Label summary = new Label("AI reasoning: " + plan.getAiSummary());
            summary.setWrapText(true);
            summary.setMaxWidth(500);
            content.getChildren().add(summary);
        }
        for (int i = 0; i < plan.getErrandCount(); i++) {
            String conflict = i < plan.getConflictCount() ? plan.getConflictFlags()[i] : null;
            Label row = new Label((i + 1) + ". " + plan.getOrderedErrandIds()[i]
                    + "  (~" + String.format("%.1f", plan.getEstimatedHours()[i]) + " h)"
                    + (conflict == null ? "" : "  [!] " + conflict));
            row.getStyleClass().add(conflict == null ? "label" : "label-danger");
            content.getChildren().add(row);
        }
        if (plan.getConflictCount() == 0) {
            content.getChildren().add(statusLine("No deadline conflicts detected."));
        }
    }

    /** Asks for an errand ID and shows ranked runners with explanations. */
    private void showRecommend() {
        content.getChildren().clear();
        content.getChildren().add(sectionTitle("Recommended runners"));

        Errand[] open = hub.myPostedErrands(user.getUserId());
        final Errand[] chosen = {null};
        javafx.scene.control.MenuButton picker = new javafx.scene.control.MenuButton("Choose an errand");
        picker.getStyleClass().add("field");
        for (int i = 0; i < open.length; i++) {
            final Errand candidate = open[i];
            javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(
                    candidate.getErrandId() + " - " + candidate.getDescription());
            item.setOnAction(e -> {
                picker.setText(candidate.getErrandId() + " - " + candidate.getDescription());
                chosen[0] = candidate;
            });
            picker.getItems().add(item);
        }

        Label results = new Label();
        results.setWrapText(true);
        results.setMaxWidth(520);
        Button show = new Button("Show recommendations");
        show.setOnAction(ev -> {
            if (chosen[0] == null) {
                return; // nothing picked yet
            }
            results.setText("Ranking runners...");
            if (runningTask != null && runningTask.isRunning()) {
                return;
            }
            String errandId = chosen[0].getErrandId();
            runningTask = new Task<>() {
                @Override
                protected Void call() {
                    MatchResult[] ranked;
                    try {
                        ranked = hub.recommendRunners(errandId);
                    } catch (ErrandNotFoundException ex) {
                        ranked = new MatchResult[0];
                    }
                    final MatchResult[] finalRanked = ranked;
                    javafx.application.Platform.runLater(() -> renderRecommendations(finalRanked));
                    return null;
                }
            };
            new Thread(runningTask).start();
        });
        content.getChildren().addAll(picker, show, results);
        if (open.length == 0) {
            content.getChildren().add(muted("Post an errand first - recommendations need an errand to rank for."));
        }
    }

    private void renderRecommendations(MatchResult[] ranked) {
        content.getChildren().removeIf(n -> "recommend-results".equals(n.getId()));
        if (ranked.length == 0) {
            content.getChildren().add(muted("No available runners right now."));
            return;
        }
        VBox resultsBox = new VBox(6);
        resultsBox.setId("recommend-results");
        for (int i = 0; i < ranked.length; i++) {
            Label name = new Label((i + 1) + ". " + ranked[i].getRunner().getName() + " ("
                    + ranked[i].getRunner().getUserId() + ")  score "
                    + String.format("%.0f/100", ranked[i].getScore()));
            name.getStyleClass().add("label-section");
            Label why = new Label(ranked[i].getExplanation());
            why.setWrapText(true);
            why.setMaxWidth(500);
            why.getStyleClass().add("label-muted");
            resultsBox.getChildren().addAll(name, why);
        }
        content.getChildren().add(resultsBox);
    }

    /** Role switch via the facade's polymorphic swap; refreshes the scene. */
    private void switchRole() {
        try {
            User swapped = hub.switchRole(user.getUserId());
            app.showDashboard(swapped);
        } catch (BusinessRuleException ex) {
            DialogUtil.showBusinessRule(ex);
        }
    }

    // --- shared row rendering -------------------------------------------------

    /**
     * One errand as a row: id, status as quiet text, description, route,
     * deadline, payment. Buttons appear only for the actions the current
     * status allows - nothing dead, nothing premature.
     */
    private VBox errandRow(Errand e, boolean requesterActions) {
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
                + "  by " + e.getDeadline()
                + (e.getRunnerId() == null || e.getRunnerId().isEmpty() ? "" : "  runner: " + e.getRunnerId()));
        route.getStyleClass().add("label-muted");

        row.getChildren().addAll(head, desc, route);

        if (requesterActions) {
            HBox actions = new HBox(8);
            String s = e.getStatus();
            if (Errand.STATUS_ACCEPTED.equals(s)) {
                actions.getChildren().add(action("Confirm acceptance", ev -> {
                    try {
                        hub.confirmAcceptance(user.getUserId(), e.getErrandId());
                        showMyErrands();
                    } catch (ErrandNotFoundException | BusinessRuleException ex) {
                        showDialog(ex);
                    }
                }));
            } else if (Errand.STATUS_COMPLETED.equals(s)) {
                boolean paid = hub.isPaymentRecorded(e.getErrandId());
                boolean rated = hub.isRated(e.getErrandId());
                if (paid) {
                    actions.getChildren().add(muted("Payment recorded (RM "
                            + String.format("%.2f", e.getPayment()) + ")."));
                } else {
                    actions.getChildren().add(action("Pay runner (RM " + String.format("%.2f", e.getPayment()) + ")", ev -> {
                        try {
                            hub.recordPayment(user.getUserId(), e.getErrandId());
                            hub.markPaid(user.getUserId(), e.getErrandId());
                            showMyErrands();
                        } catch (ErrandNotFoundException | BusinessRuleException ex) {
                            showDialog(ex);
                        }
                    }));
                }
                if (rated) {
                    actions.getChildren().add(muted("Runner rated."));
                } else {
                    actions.getChildren().add(action("Rate runner", ev -> rateDialog(e)));
                }
            }
            if (!actions.getChildren().isEmpty()) {
                row.getChildren().add(actions);
            }
        }
        return row;
    }

    /** Small rating pop-up: stars 1-5 plus a comment. */
    private void rateDialog(Errand e) {
        VBox box = new VBox(8);
        final Integer[] picked = {null};
        javafx.scene.control.MenuButton stars = Picker.stringPicker("Stars (1-5)",
                new String[]{"1", "2", "3", "4", "5"},
                value -> picked[0] = Integer.valueOf(value));
        TextField comment = new TextField();
        comment.setPromptText("Comment (optional)");
        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setAccessibleText("Rating error");
        Button submit = new Button("Submit rating");
        box.getChildren().addAll(new Label("Rate runner " + e.getRunnerId()), stars, comment, error, submit);

        javafx.scene.control.Dialog<Void> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Rate runner");
        dialog.getDialogPane().setContent(box);
        // CANCEL_CLOSE maps to the Esc key; CLOSE stays for the X button
        dialog.getDialogPane().getButtonTypes().addAll(
                javafx.scene.control.ButtonType.CANCEL_CLOSE,
                javafx.scene.control.ButtonType.CLOSE);
        submit.setOnAction(ev -> {
            if (picked[0] == null) {
                error.setText("Pick a star rating first.");
                error.setManaged(true);
                return;
            }
            try {
                Rating r = hub.rateRunner(user.getUserId(), e.getErrandId(), picked[0], comment.getText().trim());
                dialog.setResult(null);
                dialog.close();
                showMyErrands();
            } catch (InvalidInputException | ErrandNotFoundException | BusinessRuleException ex) {
                error.setText(ex.getMessage());
                error.setManaged(true);
            }
        });
        dialog.showAndWait();
    }

    private Button action(String text, javafx.event.EventHandler<javafx.event.ActionEvent> handler) {
        Button b = new Button(text);
        b.setOnAction(handler);
        return b;
    }

    private void showDialog(Exception ex) {
        if (ex instanceof InvalidInputException iie) {
            DialogUtil.showInvalidInput(iie);
        } else if (ex instanceof ErrandNotFoundException enfe) {
            DialogUtil.showErrandNotFound(enfe);
        } else if (ex instanceof BusinessRuleException bre) {
            DialogUtil.showBusinessRule(bre);
        }
    }

    private Label sectionTitle(String text) {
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

    private Label statusLine(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("label-status");
        return l;
    }
}
