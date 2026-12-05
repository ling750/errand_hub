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
import javafx.scene.layout.Region;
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
    private final VBox content = new VBox(12);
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
                + "Runners can organise accepted errands into one route with their planner.");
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
                            rows[i].dropoffValue[0], rows[i].deadlineText(),
                            rows[i].parsePayment(), rows[i].urgent.isSelected());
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
                summary.append(" Check recommended runners to get them picked up.");
            }
            error.setText(summary.toString());
            error.setManaged(true);
            if (okCount > 0 && failureCount == 0) {
                showMyErrands();
            }
        });

        HBox buttonRow = new HBox(8);
        buttonRow.getChildren().addAll(add, post);
        content.getChildren().addAll(rowsBox, error, buttonRow);
    }

    /** One editable row of the batch-entry form; fields are package-visible to the owner. */
    private static final class ErrandEntryRow {
        final VBox root = new VBox(4);
        final TextField category = new TextField();
        final TextField description = new TextField();
        final String[] pickupValue = {null};
        final String[] dropoffValue = {null};
        final javafx.scene.control.DatePicker date = new javafx.scene.control.DatePicker();
        final TimePicker time = new TimePicker();
        final TextField payment = new TextField();
        final javafx.scene.control.CheckBox urgent = new javafx.scene.control.CheckBox(
                "Urgent - needs immediate attention");
        private final Label number;
        private final Runnable onRemove;

        ErrandEntryRow(int index, Runnable onRemove) {
            this.onRemove = onRemove;
            this.number = new Label("Errand " + index);
            number.getStyleClass().add("label-muted");

            category.setPromptText("e.g. Parcel pickup");
            category.getStyleClass().add("field");
            description.setPromptText("e.g. Collect parcel at UM Central, deliver to KK12");
            description.getStyleClass().add("field");
            description.setPrefWidth(416);
            date.setPromptText("Date");
            date.getStyleClass().add("field");
            date.setPrefWidth(152);
            payment.setPromptText("RM 1-500");
            payment.getStyleClass().add("field");
            // only digits, one dot, 2 decimals - the facade still re-validates
            payment.setTextFormatter(new javafx.scene.control.TextFormatter<>(change -> {
                String newText = change.getControlNewText();
                if (newText.matches("\\d{0,3}(\\.\\d{0,2})?")) {
                    return change;
                }
                return null;
            }));
            javafx.scene.control.MenuButton pickup = Picker.landmarkPicker("Choose landmark",
                    value -> pickupValue[0] = value);
            pickup.getStyleClass().add("field");
            javafx.scene.control.MenuButton dropoff = Picker.landmarkPicker("Choose landmark",
                    value -> dropoffValue[0] = value);
            dropoff.getStyleClass().add("field");

            Button remove = new Button("Remove");
            remove.getStyleClass().add("button-quiet");
            remove.setOnAction(ev -> onRemove.run());

            HBox deadlineRow = new HBox(8);
            deadlineRow.getChildren().addAll(date, time.getRoot());

            root.getStyleClass().add("errand-row");
            root.getChildren().addAll(number,
                    fieldGroup("Category", category),
                    fieldGroup("Description", description),
                    fieldGroup("Pickup location", pickup),
                    fieldGroup("Drop-off location", dropoff),
                    fieldGroup("Deadline", deadlineRow),
                    fieldGroup("Payment (RM 1-500)", payment),
                    urgent, remove);
        }

        /** Updates the label after rows shift left on removal. */
        void renumber(int index) {
            number.setText("Errand " + index);
        }

        /** Deadline as yyyy-MM-dd HH:mm; null when no date chosen yet. */
        String deadlineText() {
            if (date.getValue() == null) {
                return null;
            }
            return date.getValue() + " " + time.timeText();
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
        results.setMaxWidth(512);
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
        // button sits tight under the picker, like a label-to-field pair
        VBox pickerAndButton = new VBox(2);
        pickerAndButton.getChildren().addAll(fieldGroup("Errand", picker), show);
        content.getChildren().addAll(pickerAndButton, results);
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
            name.getStyleClass().add("label-rowhead");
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
     * One errand as a card: id + status badge + price at the top, the
     * description as the card's title, route/deadline/runner as meta dots,
     * and the one action the current status allows. Nothing dead, nothing
     * premature.
     */
    private VBox errandRow(Errand e, boolean requesterActions) {
        VBox row = new VBox(8);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        Label id = new Label(e.getErrandId());
        id.getStyleClass().add("label-rowhead");
        Label badge = statusBadge(e.getStatus());
        Label urgent = urgentBadge(e);
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, badge, urgent, spacer, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(512);

        row.getChildren().addAll(head, desc, metaRow(e));

        if (requesterActions) {
            HBox actions = new HBox(8);
            String s = e.getStatus();
            if (Errand.STATUS_ACCEPTED.equals(s)) {
                // runner is working on it; nothing for the requester to do yet
                actions.getChildren().add(muted("Accepted by " + e.getRunnerId()
                        + " - waiting for the runner to complete it."));
            } else if (Errand.STATUS_COMPLETED.equals(s)) {
                // payment -> mark as paid -> rate: exactly one action at a time
                boolean recorded = hub.isPaymentRecorded(e.getErrandId());
                boolean rated = hub.isRated(e.getErrandId());
                if (!recorded) {
                    actions.getChildren().add(action("Record payment (RM "
                            + String.format("%.2f", e.getPayment()) + ")", ev -> {
                        try {
                            hub.recordPayment(user.getUserId(), e.getErrandId());
                            showMyErrands();
                        } catch (ErrandNotFoundException | BusinessRuleException ex) {
                            showDialog(ex);
                        }
                    }));
                } else {
                    boolean markedPaid = hub.isPaymentMarkedPaid(e.getErrandId());
                    if (!markedPaid) {
                        actions.getChildren().add(action("Mark as paid (RM "
                                + String.format("%.2f", e.getPayment()) + ")", ev -> {
                            try {
                                hub.markPaid(user.getUserId(), e.getErrandId());
                                showMyErrands();
                            } catch (ErrandNotFoundException | BusinessRuleException ex) {
                                showDialog(ex);
                            }
                        }));
                    } else if (!rated) {
                        actions.getChildren().add(action("Rate runner", ev -> rateDialog(e)));
                    } else {
                        actions.getChildren().add(muted("Runner paid and rated - errand closed."));
                    }
                }
            }
            if (!actions.getChildren().isEmpty()) {
                row.getChildren().add(actions);
            }
        }
        if (hub.isChatOpen(e)) {
            Button chat = new Button("Chat with " + e.getRunnerId());
            chat.getStyleClass().add("button-quiet");
            chat.setOnAction(ev -> new ChatDialog(hub, user, e).show());
            HBox chatRow = new HBox(8);
            chatRow.getChildren().add(chat);
            row.getChildren().add(chatRow);
        }
        return row;
    }

    /** "URGENT" badge for flagged errands (worded, never colour alone).
     *  Non-urgent and Completed errands get an empty label, never null:
     *  JavaFX refuses null children and would crash the whole dashboard
     *  build. Completed errands keep the urgency info in the history log
     *  only. */
    private Label urgentBadge(Errand e) {
        if (!e.isUrgent() || Errand.STATUS_COMPLETED.equals(e.getStatus())) {
            return new Label();
        }
        Label badge = new Label("URGENT");
        badge.getStyleClass().addAll("badge", "badge-urgent");
        return badge;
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

    /** Route / deadline / runner as dot + text meta items in one row. */
    private HBox metaRow(Errand e) {
        HBox meta = new HBox(16);
        meta.getChildren().add(metaItem(e.getPickupLocation() + " > " + e.getDropoffLocation(), ""));
        meta.getChildren().add(metaItem(e.getDeadline(), "meta-dot-peach"));
        if (e.getRunnerId() != null && !e.getRunnerId().isEmpty()) {
            meta.getChildren().add(metaItem(e.getRunnerId(), "meta-dot-saffron"));
        }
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

    /** Small rating pop-up: stars 1-5 plus a comment, Submit and Cancel side by side. */
    private void rateDialog(Errand e) {
        VBox box = new VBox(8);
        final Integer[] picked = {null};
        javafx.scene.control.MenuButton stars = Picker.stringPicker("Choose stars",
                new String[]{"1", "2", "3", "4", "5"},
                value -> picked[0] = Integer.valueOf(value));
        stars.getStyleClass().add("field");
        TextField comment = new TextField();
        comment.getStyleClass().add("field");
        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setAccessibleText("Rating error");
        Button submit = new Button("Submit rating");
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("button-quiet");
        HBox buttons = new HBox(8);
        buttons.getChildren().addAll(submit, cancel);
        box.getChildren().addAll(new Label("Rate runner " + e.getRunnerId()),
                fieldGroup("Stars", stars),
                fieldGroup("Comment", comment),
                error, buttons);

        javafx.scene.control.Dialog<Void> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Rate runner");
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        // a hidden cancel button type drives closing (and Esc): firing it
        // is the reliable path - setResult(null)+close() alone leaves the
        // dialog showing
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CANCEL);
        dialog.setResult(null);
        Button hidden = (Button) dialog.getDialogPane().lookupButton(javafx.scene.control.ButtonType.CANCEL);
        hidden.setVisible(false);
        cancel.setOnAction(ev -> hidden.fire());
        submit.setOnAction(ev -> {
            if (picked[0] == null) {
                error.setText("Pick a star rating first.");
                error.setManaged(true);
                sizeDialogToContent(dialog);
                return;
            }
            try {
                Rating r = hub.rateRunner(user.getUserId(), e.getErrandId(), picked[0], comment.getText().trim());
                hidden.fire();
                showMyErrands();
            } catch (InvalidInputException | ErrandNotFoundException | BusinessRuleException ex) {
                error.setText(ex.getMessage());
                error.setManaged(true);
                sizeDialogToContent(dialog);
            }
        });
        dialog.showAndWait();
    }

    /**
     * A shown dialog keeps its initial window size, so content that grows
     * (an error label becoming managed) would squeeze the button row to
     * its minimum height. Resizing the window to the content prevents
     * that shrink.
     */
    private void sizeDialogToContent(javafx.scene.control.Dialog<?> dialog) {
        javafx.stage.Window window = dialog.getDialogPane().getScene() == null
                ? null : dialog.getDialogPane().getScene().getWindow();
        if (window != null) {
            window.sizeToScene();
        }
    }

    private Button action(String text, javafx.event.EventHandler<javafx.event.ActionEvent> handler) {
        Button b = new Button(text);
        b.setOnAction(handler);
        return b;
    }

    private static Label fieldLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("field-label");
        return l;
    }

    /** Label and field as one tight group (2px inside; the parent's gap separates groups). */
    private static VBox fieldGroup(String text, javafx.scene.Node field) {
        VBox group = new VBox(2);
        group.getChildren().addAll(fieldLabel(text), field);
        return group;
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
        l.setMaxWidth(512);
        return l;
    }

    private Label statusLine(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("label-status");
        return l;
    }
}
