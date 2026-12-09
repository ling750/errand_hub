package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.PlannerSchedule;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.User;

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
 * Requester dashboard: post errands, track their progress, pay and rate
 * runners, cancel ongoing errands. Every action goes through
 * ErrandHubService.
 */
public class RequesterDashboard {

    private final ErrandHubApp app;
    private final ErrandHubService hub;
    private final User user;
    private final BorderPane root = new BorderPane();
    private final VBox content = new VBox(12);
    private Label roleLabel;
    private Button activeItem; // sidebar item of the current screen

    public RequesterDashboard(ErrandHubApp app, ErrandHubService hub, User user) {
        this.app = app;
        this.hub = hub;
        this.user = user;
        buildSidebar();
        root.setCenter(new ScrollPane(content));
        // fuller gutters: the window is opened maximized and cards grow
        // with it, so 24px sides keep the content off the sidebar edge
        content.setPadding(new Insets(24));
        showMyErrands();
    }

    public BorderPane getRoot() {
        return root;
    }

    /** Left navigation; every item is wired to a real screen. */
    private void buildSidebar() {
        VBox sidebar = new VBox(8);
        sidebar.getStyleClass().add("sidebar");

        Label brand = new Label("Errand Hub");
        brand.getStyleClass().add("sidebar-brand");
        roleLabel = new Label(user.getName() + " - Requester");
        roleLabel.getStyleClass().add("sidebar-role");
        sidebar.getChildren().addAll(brand, roleLabel);
        addSidebarHeading(sidebar, "MY ERRANDS");
        activeItem = addItem(sidebar, "My errands", () -> {
            selectedStage = null; // sidebar re-entry opens the default tab
            showMyErrands();
        });
        addItem(sidebar, "Post errands", this::showPostForm);
        addSidebarHeading(sidebar, "ACCOUNT");
        addItem(sidebar, "Profile", this::showProfile);
        addItem(sidebar, "Switch to Runner", () -> switchRole());
        sidebar.getChildren().add(new Region());
        VBox.setVgrow(sidebar.getChildren().get(sidebar.getChildren().size() - 1),
                javafx.scene.layout.Priority.ALWAYS);
        addItem(sidebar, "Log out", () -> app.showLogin());

        root.setLeft(sidebar);
    }

    /** Small caps group label in the sidebar. */
    private void addSidebarHeading(VBox sidebar, String text) {
        Label heading = new Label(text);
        heading.getStyleClass().add("sidebar-group");
        VBox.setMargin(heading, new Insets(12, 0, 0, 0));
        sidebar.getChildren().add(heading);
    }

    /** One nav item; remembers it so the active screen can be highlighted. */
    private Button addItem(VBox sidebar, String text, Runnable action) {
        Button item = new Button(text);
        item.getStyleClass().add("sidebar-item");
        item.setOnAction(e -> {
            setActiveSidebarItem(item);
            action.run();
        });
        sidebar.getChildren().add(item);
        return item;
    }

    /** Colour-only highlight of the current screen (no size change). */
    private void setActiveSidebarItem(Button item) {
        if (activeItem != null) {
            activeItem.getStyleClass().remove("sidebar-item-active");
        }
        if (item != null && !item.getStyleClass().contains("sidebar-item-active")) {
            item.getStyleClass().add("sidebar-item-active");
        }
        activeItem = item;
    }

    /** My errands as one page per lifecycle stage: chip tabs under the
     *  header pick the stage, and the page lists only that stage's
     *  errands. The default tab is the first stage that has errands
     *  (active work first), unless a tab was already chosen - actions
     *  refresh the page but keep the user on their tab. Actions stay
     *  gated by status exactly as before (the card buttons decide
     *  themselves). */
    private String selectedStage; // null = default (first non-empty)

    private void showMyErrands() {
        Errand[] errands = hub.myPostedErrands(user.getUserId());

        // plain-array buckets by lifecycle stage (course rule: no Collections)
        Errand[] pending = new Errand[errands.length];
        Errand[] accepted = new Errand[errands.length];
        Errand[] completed = new Errand[errands.length];
        Errand[] paid = new Errand[errands.length];
        Errand[] rated = new Errand[errands.length];
        Errand[] cancelled = new Errand[errands.length];
        int nPending = 0, nAccepted = 0, nCompleted = 0, nPaid = 0, nRated = 0, nCancelled = 0;
        for (Errand e : errands) {
            String s = e.getStatus();
            if (Errand.STATUS_CANCELLED.equals(s)) {
                cancelled[nCancelled++] = e;
            } else if (Errand.STATUS_PENDING.equals(s)) {
                pending[nPending++] = e;
            } else if (Errand.STATUS_ACCEPTED.equals(s)) {
                accepted[nAccepted++] = e;
            } else if (isFullyClosed(e)) {
                rated[nRated++] = e;
            } else if (hub.isPaymentMarkedPaid(e.getErrandId())) {
                paid[nPaid++] = e; // paid but not yet rated: rating still due
            } else {
                completed[nCompleted++] = e;
            }
        }

        content.getChildren().clear();
        content.getChildren().add(screenHeader("My errands", errands.length + " posted"));
        if (errands.length == 0) {
            content.getChildren().add(emptyState("Nothing posted yet",
                    "Post your first errand and a nearby runner will pick it up."));
            return;
        }

        // tab bar: one page per stage; the first non-empty stage opens
        HBox tabs = new HBox(8);
        tabs.getStyleClass().add("status-tabs");
        final String[] stages = {"Pending", "Accepted", "Completed", "Paid", "Rated", "Cancelled"};
        final int[] counts = {nPending, nAccepted, nCompleted, nPaid, nRated, nCancelled};
        final Errand[][] buckets = {pending, accepted, completed, paid, rated, cancelled};
        final String[] hints = {
                "Waiting for a runner to accept.",
                "A runner is on it.",
                "Payment or rating still due.",
                "Payment done - rate the runner to close the errand.",
                "Paid and rated - errand closed.",
                "Withdrawn errands."};
        int first = 0;
        while (first < stages.length && counts[first] == 0) {
            first++;
        }
        // restore the user's chosen tab across refreshes; fall back to the
        // default when none was picked or its bucket emptied out
        int open = first;
        if (selectedStage != null) {
            for (int i = 0; i < stages.length; i++) {
                if (stages[i].equals(selectedStage)) {
                    if (counts[i] > 0 || i == first) {
                        open = i;
                    }
                    break;
                }
            }
        }
        for (int i = 0; i < stages.length; i++) {
            final int index = i;
            Button tab = new Button(stages[i] + " (" + counts[i] + ")");
            tab.getStyleClass().add("status-tab");
            if (i == open) {
                tab.getStyleClass().add("status-tab-active");
            }
            tab.setOnAction(ev -> {
                selectedStage = stages[index];
                for (javafx.scene.Node sibling : tabs.getChildren()) {
                    sibling.getStyleClass().remove("status-tab-active");
                }
                tab.getStyleClass().add("status-tab-active");
                renderStatusPage(buckets[index], counts[index], hints[index]);
            });
            tabs.getChildren().add(tab);
        }
        content.getChildren().add(tabs);

        renderStatusPage(buckets[open], counts[open], hints[open]);
    }

    /** Renders one status page below the tab bar. */
    private void renderStatusPage(Errand[] page, int count, String hint) {
        // drop previous page cards, keep header + tab bar
        content.getChildren().removeIf(
                node -> node.getStyleClass().contains("card")
                        || node.getStyleClass().contains("empty-state"));
        if (count == 0) {
            content.getChildren().add(emptyState("Nothing here",
                    hint + " Check the other status tabs."));
            return;
        }
        for (int i = 0; i < count; i++) {
            content.getChildren().add(errandRow(page[i], true));
        }
    }

    /** A completed errand is "closed" once payment is marked paid AND the
     *  runner is rated (the end of the requester's sequential flow). */
    private boolean isFullyClosed(Errand e) {
        return Errand.STATUS_COMPLETED.equals(e.getStatus())
                && hub.isPaymentMarkedPaid(e.getErrandId())
                && hub.isRated(e.getErrandId());
    }

    /**
     * Multi-errand entry form: rows of errands to post in one batch.
     * Rows are kept in plain parallel arrays (course rule: no Collections);
     * posting submits every complete row, reporting per-row results.
     */
    private void showPostForm() {
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Post errands", "up to 10 per batch"));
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
                    // the data file is line-based: collapse newlines to spaces
                    String desc = rows[i].description.getText().trim().replaceAll("\\s+", " ");
                    hub.createErrand(user.getUserId(), rows[i].category.getText().trim(),
                            desc, rows[i].pickupValue[0],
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
        final javafx.scene.control.TextArea description = new javafx.scene.control.TextArea();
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
            // 25-char cap with a live counter that turns red from 20 chars
            category.setTextFormatter(new javafx.scene.control.TextFormatter<>(change -> {
                String newText = change.getControlNewText();
                if (newText.length() <= 25) {
                    return change;
                }
                return null;
            }));

            description.setPromptText("e.g. Collect parcel at UM Central, deliver to KK12. "
                    + "Any details the runner should know.");
            description.getStyleClass().add("text-area");
            description.setWrapText(true);
            // compact box: 2 rows (JavaFX auto-grows text areas otherwise)
            description.setPrefRowCount(2);
            // 300-char cap with a live counter that turns red from 250 chars
            description.setTextFormatter(new javafx.scene.control.TextFormatter<>(change -> {
                String newText = change.getControlNewText();
                if (newText.length() <= 300) {
                    return change;
                }
                return null;
            }));
            date.setPromptText("Date");
            date.getStyleClass().add("field");
            date.setPrefWidth(152);
            payment.setPromptText("1-500");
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
            javafx.scene.control.MenuButton dropoff = Picker.landmarkPickerWithSame("Choose landmark",
                    value -> dropoffValue[0] = value);
            dropoff.getStyleClass().add("field");

            Button remove = new Button("Remove");
            remove.getStyleClass().add("button-quiet");
            remove.setOnAction(ev -> onRemove.run());

            HBox deadlineRow = new HBox(8);
            deadlineRow.getChildren().addAll(date, time.getRoot());

            root.getStyleClass().add("errand-row");
            root.getChildren().addAll(number,
                    countedFieldGroup("Category", category, 20, 25),
                    countedFieldGroup("Description", description, 250, 300),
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

   private void showProfile() {
        content.getChildren().clear();

        double rating = hub.getRunnerAverageRating(user.getUserId());
        RunnerProfileView profileView = new RunnerProfileView(
                user.getUserId(),
                user.getName(),
                rating,
                user.getPhotoPath()
        );

        profileView.setOnSaveProfile((newName, newPhotoPath) -> {
            hub.updateProfile(user.getUserId(), newName, newPhotoPath);
            roleLabel.setText(newName + " _ Requester");
        });

        // plain-array build (course rule: no JavaFX collections for object
        // storage): count pass then fill pass over the posted errands
        var posted = hub.myPostedErrands(user.getUserId());
        RunnerProfileView.EarningRecord[] records = new RunnerProfileView.EarningRecord[posted.length];
        double totalSpent = 0.0;
        int n = 0;

        for (int i = 0; i < posted.length; i++) {
            var e = posted[i];
            var p = hub.getPaymentForErrand(e.getErrandId());
            double amount = (p != null) ? p.getAmount() : e.getPayment();
            if (hub.isPaymentMarkedPaid(e.getErrandId())) {
                totalSpent += amount;
            }

            records[n++] = new RunnerProfileView.EarningRecord(
                    e.getErrandId(),
                    e.getDescription(),
                    e.isOnSite() ? e.getPickupLocation() + " (on-site)"
                            : e.getPickupLocation() + " -> " + e.getDropoffLocation(),
                    amount
            );
        }

        profileView.configureAsRequester(totalSpent, records, n);
        content.getChildren().add(profileView);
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
        Label chip = new Label(e.getCategory());
        chip.getStyleClass().add("chip-category");
        Label badge = statusBadge(e.getStatus());
        Label urgent = urgentBadge(e);
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, chip, badge, urgent, spacer, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(736);

        row.getChildren().addAll(head, desc, metaRow(e));

        if (requesterActions) {
            // status message on its own row; every button sits together in
            // one bottom-left row so they align across cards
            String s = e.getStatus();
            Button primary = null;
            Label message = null;
            if (Errand.STATUS_ACCEPTED.equals(s)) {
                message = muted("Accepted by " + e.getRunnerId()
                        + " - waiting for the runner to complete it.");
                primary = action("Cancel errand", ev -> {
                    try {
                        hub.cancelErrand(user.getUserId(), e.getErrandId());
                        showMyErrands();
                    } catch (ErrandNotFoundException | BusinessRuleException ex) {
                        showDialog(ex);
                    }
                });
            } else if (Errand.STATUS_PENDING.equals(s)) {
                // not accepted yet: the requester can withdraw it
                message = muted("Waiting for a runner to accept.");
                primary = action("Cancel errand", ev -> {
                    try {
                        hub.cancelErrand(user.getUserId(), e.getErrandId());
                        showMyErrands();
                    } catch (ErrandNotFoundException | BusinessRuleException ex) {
                        showDialog(ex);
                    }
                });
            } else if (Errand.STATUS_COMPLETED.equals(s)) {
                // payment -> mark as paid -> rate: exactly one action at a time
                boolean recorded = hub.isPaymentRecorded(e.getErrandId());
                boolean rated = hub.isRated(e.getErrandId());
                if (!recorded) {
                    primary = action("Record payment (RM "
                            + String.format("%.2f", e.getPayment()) + ")", ev -> {
                        try {
                            hub.recordPayment(user.getUserId(), e.getErrandId());
                            showMyErrands();
                        } catch (ErrandNotFoundException | BusinessRuleException ex) {
                            showDialog(ex);
                        }
                    });
                } else {
                    boolean markedPaid = hub.isPaymentMarkedPaid(e.getErrandId());
                    if (!markedPaid) {
                        primary = action("Mark as paid (RM "
                                + String.format("%.2f", e.getPayment()) + ")", ev -> {
                            try {
                                hub.markPaid(user.getUserId(), e.getErrandId());
                                showMyErrands();
                            } catch (ErrandNotFoundException | BusinessRuleException ex) {
                                showDialog(ex);
                            }
                        });
                    } else if (!rated) {
                        primary = action("Rate runner", ev -> rateDialog(e));
                    } else {
                        message = muted("Runner paid and rated - errand closed.");
                    }
                }
            }
            if (message != null) {
                row.getChildren().add(message);
            }
            if (Errand.STATUS_ACCEPTED.equals(s) && e.getRunnerId() != null
                    && !e.getRunnerId().isEmpty()) {
                row.getChildren().add(runnerProfileRow(e.getRunnerId()));
            }
            HBox actions = new HBox(8);
            actions.setAlignment(javafx.geometry.Pos.BOTTOM_RIGHT);
            if (primary != null) {
                actions.getChildren().add(primary);
            }
            if (hub.isChatOpen(e)) {
                Button chat = new Button("Chat with " + e.getRunnerId());
                chat.getStyleClass().add("button-soft");
                chat.setOnAction(ev -> new ChatDialog(hub, user, e, getWindow()).show());
                actions.getChildren().add(chat);
            }
            if (!actions.getChildren().isEmpty()) {
                row.getChildren().add(actions);
            }
        }
        return row;
    }

    /**
     * Runner profile row shown once an errand is Accepted: circular avatar
     * (uploaded photo, or the runner's initials on a plain circle) next
     * to a two-line block - display name on the first line, small stars
     * with a dot separator and the numeric rating on the second.
     */
    private HBox runnerProfileRow(String runnerId) {
        HBox row = new HBox(10);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        com.strawberryespresso.model.User runner = hub.getUserById(runnerId);
        String displayName = (runner != null && runner.getName() != null && !runner.getName().isEmpty())
                ? runner.getName() : runnerId;
        String photoPath = (runner != null) ? runner.getPhotoPath() : "";

        // circular avatar: photo when set, initials otherwise (never null)
        javafx.scene.image.ImageView avatar = new javafx.scene.image.ImageView();
        avatar.setFitWidth(36);
        avatar.setFitHeight(36);
        avatar.setPreserveRatio(false);
        avatar.setClip(new javafx.scene.shape.Circle(18, 18, 18));
        boolean photoLoaded = false;
        if (photoPath != null && !photoPath.isBlank()) {
            try {
                avatar.setImage(new javafx.scene.image.Image(photoPath, true));
                photoLoaded = true;
            } catch (Exception ignored) {
                // broken path: fall back to initials below
            }
        }
        javafx.scene.layout.StackPane avatarFrame;
        if (!photoLoaded) {
            Label initials = new Label(initialsOf(displayName));
            initials.getStyleClass().add("avatar-initials");
            avatarFrame = new javafx.scene.layout.StackPane(avatar, initials);
        } else {
            avatarFrame = new javafx.scene.layout.StackPane(avatar);
        }
        avatarFrame.getStyleClass().add("avatar-frame");

        // two-line block: name, then small stars + dot + numeric rating
        Label name = new Label(displayName);
        name.getStyleClass().add("label-rowhead");

        double average = hub.getRunnerAverageRating(runnerId);
        HBox ratingLine = new HBox(6);
        ratingLine.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        HBox stars = StarRating.displayFor((int) Math.round(average), 14);
        Label dot = new Label("\u2022");
        dot.getStyleClass().add("label-muted");
        Label value = new Label(average > 0 ? String.format("%.1f", average) : "new");
        value.getStyleClass().add("label-muted");
        ratingLine.getChildren().addAll(stars, dot, value);

        VBox details = new VBox(2);
        details.getChildren().addAll(name, ratingLine);

        row.getChildren().addAll(avatarFrame, details);
        row.setAccessibleText("Runner " + displayName + ", rating "
                + (average > 0 ? String.format("%.1f", average) : "new") + " out of 5");
        return row;
    }

    /** Up to two initials of a display name, e.g. "Elin Lim" -> "EL". */
    private String initialsOf(String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return "?";
        String[] words = trimmed.split("\\s+");
        StringBuilder sb = new StringBuilder();
        sb.append(Character.toUpperCase(words[0].charAt(0)));
        if (words.length > 1) {
            sb.append(Character.toUpperCase(words[words.length - 1].charAt(0)));
        }
        return sb.toString();
    }

    /** "URGENT" badge for flagged errands (worded, never colour alone).
     *  Non-urgent and Completed errands get an empty label, never null:
     *  JavaFX refuses null children and would crash the whole dashboard
     *  build. Completed errands keep the urgency info in the history log
     *  only. */
    private Label urgentBadge(Errand e) {        if (!e.isUrgent() || Errand.STATUS_COMPLETED.equals(e.getStatus())
                || Errand.STATUS_CANCELLED.equals(e.getStatus())) {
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
                : Errand.STATUS_CANCELLED.equals(status) ? "badge-cancelled"
                : "badge-completed");
        return badge;
    }

    /** Route / deadline / runner meta items in one row; the route uses a
     *  small teal arrow between pickup and drop-off. */
    private HBox metaRow(Errand e) {
        HBox meta = new HBox(16);
        meta.getChildren().add(routeItem(e.getPickupLocation(), e.getDropoffLocation()));
        meta.getChildren().add(metaItem(e.getDeadline(), "meta-dot-peach"));
        if (e.getRunnerId() != null && !e.getRunnerId().isEmpty()) {
            meta.getChildren().add(metaItem(e.getRunnerId(), "meta-dot-saffron"));
        }
        return meta;
    }

    /** Pickup -> drop-off with a small teal arrow; on-site errands show
     *  "<pickup> (on-site)" with no arrow (no delivery leg). */
    private HBox routeItem(String pickup, String dropoff) {
        HBox item = new HBox(6);
        boolean onSite = com.strawberryespresso.model.Errand.DROP_OFF_SAME.equals(dropoff);
        Label from = new Label(onSite ? pickup + " (on-site)" : pickup);
        from.getStyleClass().add("meta-text");
        item.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        if (onSite) {
            item.getChildren().add(from);
            return item;
        }
        Region arrow = new Region();
        arrow.getStyleClass().add("route-arrow");
        Label to = new Label(dropoff);
        to.getStyleClass().add("meta-text");
        item.getChildren().addAll(from, arrow, to);
        return item;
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

    /** Small rating pop-up: star icons 1-5 plus a comment, Submit and Cancel side by side. */
    private void rateDialog(Errand e) {
        VBox box = new VBox(8);
        final Integer[] picked = {null};
        StarRating stars = new StarRating(value -> picked[0] = value == 0 ? null : value);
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
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        // a hidden cancel button type drives closing (and Esc): firing it
        // is the reliable path - setResult(null)+close() alone leaves the
        // dialog showing
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CANCEL);
        dialog.setResult(null);
        Button hidden = (Button) dialog.getDialogPane().lookupButton(javafx.scene.control.ButtonType.CANCEL);
        // unmanaged as well as invisible: a merely invisible button keeps
        // its layout slot, leaving dead space below the form
        hidden.setVisible(false);
        hidden.setManaged(false);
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

    /**
     * Field group with a character-cap counter beside the label. The
     * counter appears only once the warn threshold is reached (20/25,
     * 250/300) and is red from that point: a warning indicator near the
     * cap, not a running tally. Pos.BASELINE_LEFT aligns the counter's
     * text with the label's text.
     */
    private static VBox countedFieldGroup(String text, javafx.scene.control.TextInputControl field,
                                          int warnAt, int cap) {
        Label label = fieldLabel(text);
        Label counter = new Label(warnAt + "/" + cap);
        counter.getStyleClass().add("label-counter-over");
        counter.setManaged(false);
        counter.setVisible(false);
        Runnable update = () -> {
            int len = field.getText().length();
            counter.setText(len + "/" + cap);
            boolean over = len >= warnAt;
            counter.setManaged(over);
            counter.setVisible(over);
        };
        field.textProperty().addListener((obs, oldText, newText) -> update.run());
        HBox labelRow = new HBox(8, label, counter);
        labelRow.setAlignment(javafx.geometry.Pos.BASELINE_LEFT);
        VBox group = new VBox(2);
        group.getChildren().addAll(labelRow, field);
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

    /** Main window for dialog ownership, resolved from the live scene. */
    private javafx.stage.Window getWindow() {
        return root.getScene() == null ? null : root.getScene().getWindow();
    }

    /** Screen title with a summary chip beside it (e.g. "3 open errands"). */
    private HBox screenHeader(String text, String countText) {
        HBox header = new HBox(8);
        header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label title = new Label(text);
        title.getStyleClass().add("label-section");
        Label count = new Label(countText);
        count.getStyleClass().add("label-count");
        header.getChildren().addAll(title, count);
        return header;
    }

    /** Worded empty state: hint card guiding to the next action. */
    private VBox emptyState(String title, String hint) {
        VBox box = new VBox(4);
        box.getStyleClass().add("empty-state");
        Label head = new Label(title);
        head.getStyleClass().add("label-rowhead");
        Label body = muted(hint);
        box.getChildren().addAll(head, body);
        return box;
    }

    private Label muted(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("label-muted");
        l.setWrapText(true);
        l.setMaxWidth(736);
        return l;
    }

}
