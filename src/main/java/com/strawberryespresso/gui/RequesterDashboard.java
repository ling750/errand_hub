package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.User;

import javafx.animation.FadeTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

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
    private final VBox content = new VBox(14);
    private Label sidebarNameLabel;
    private StackPane sidebarAvatarBadge;
    private Button activeItem;
    private String selectedStage;

    public RequesterDashboard(ErrandHubApp app, ErrandHubService hub, User user) {
        this.app = app;
        this.hub = hub;
        this.user = user;
        root.getStyleClass().add("role-requester");
        buildSidebar();
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        root.setCenter(scroll);
        content.setPadding(new Insets(24, 28, 28, 28));
        showMyErrands();
    }

    public BorderPane getRoot() {
        return root;
    }

    /** Left navigation with signed-in identity block and vector icons. */
    private void buildSidebar() {
        VBox sidebar = new VBox(6);
        sidebar.getStyleClass().add("sidebar");

        HBox brandRow = new HBox(8, HubIcons.icon(HubIcons.PACKAGE, 18, "#99f6e4"));
        Label brand = new Label("Errand Hub");
        brand.getStyleClass().add("sidebar-brand");
        brandRow.getChildren().add(brand);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(brandRow, new Insets(0, 0, 10, 4));

        // Signed-in identity block
        sidebarAvatarBadge = new StackPane();
        sidebarAvatarBadge.getStyleClass().add("sidebar-avatar");

        sidebarNameLabel = new Label(user.getName());
        sidebarNameLabel.getStyleClass().add("sidebar-user-name");
        Label rolePill = new Label("Requester");
        rolePill.getStyleClass().add("sidebar-role");
        VBox idText = new VBox(1, sidebarNameLabel, rolePill);
        HBox identityCard = new HBox(10, refreshSidebarAvatar(), idText);
        identityCard.getStyleClass().add("sidebar-identity");
        identityCard.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(identityCard, new Insets(0, 0, 10, 0));

        sidebar.getChildren().addAll(brandRow, identityCard);

        addSidebarHeading(sidebar, "MY ERRANDS");
        activeItem = addItem(sidebar, "My errands", HubIcons.CLIPBOARD_LIST, () -> {
            selectedStage = null;
            showMyErrands();
        });
        setActiveSidebarItem(activeItem);
        addItem(sidebar, "Post errands", HubIcons.PLUS_CIRCLE, this::showPostForm);

        addSidebarHeading(sidebar, "ACCOUNT");
        addItem(sidebar, "Profile", HubIcons.USER, this::showProfile);
        addItem(sidebar, "Switch to Runner", HubIcons.ARROW_LEFT_RIGHT, this::switchRole);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        sidebar.getChildren().add(spacer);

        Button logout = new Button("Log out", HubIcons.icon(HubIcons.LOG_OUT, 15, "#fecaca"));
        logout.setGraphicTextGap(10);
        logout.getStyleClass().add("sidebar-logout");
        logout.setOnAction(e -> app.showLogin());
        sidebar.getChildren().add(logout);

        root.setLeft(sidebar);
    }

    /** Rebuilds the sidebar avatar from the current photo, falling back to initials. */
    private StackPane refreshSidebarAvatar() {
        sidebarAvatarBadge.getChildren().clear();
        String photoPath = user.getPhotoPath();
        boolean photoLoaded = false;
        if (photoPath != null && !photoPath.isBlank()) {
            try {
                javafx.scene.image.Image img = new javafx.scene.image.Image(photoPath, true);
                if (!img.isError()) {
                    javafx.scene.image.ImageView avatar = new javafx.scene.image.ImageView(img);
                    avatar.setFitWidth(34);
                    avatar.setFitHeight(34);
                    avatar.setPreserveRatio(false);
                    avatar.setClip(new javafx.scene.shape.Circle(17, 17, 17));
                    sidebarAvatarBadge.getChildren().add(avatar);
                    photoLoaded = true;
                }
            } catch (Exception ignored) {
            }
        }
        if (!photoLoaded) {
            Label initials = new Label(initialsOf(user.getName()));
            initials.getStyleClass().add("sidebar-avatar-text");
            sidebarAvatarBadge.getChildren().add(initials);
        }
        return sidebarAvatarBadge;
    }

    private void addSidebarHeading(VBox sidebar, String text) {
        Label heading = new Label(text);
        heading.getStyleClass().add("sidebar-group");
        VBox.setMargin(heading, new Insets(8, 0, 2, 0));
        sidebar.getChildren().add(heading);
    }

    private Button addItem(VBox sidebar, String text, String iconPath, Runnable action) {
        Button item = new Button(text, HubIcons.icon(iconPath, 16, "#e2e8f0"));
        item.setGraphicTextGap(10);
        item.getStyleClass().add("sidebar-item");
        item.setOnAction(e -> {
            setActiveSidebarItem(item);
            action.run();
        });
        sidebar.getChildren().add(item);
        return item;
    }

    private void setActiveSidebarItem(Button item) {
        if (activeItem != null) {
            activeItem.getStyleClass().remove("sidebar-item-active");
        }
        activeItem = item;
        if (activeItem != null && !activeItem.getStyleClass().contains("sidebar-item-active")) {
            activeItem.getStyleClass().add("sidebar-item-active");
        }
    }

    private void animateContent() {
        HubMotion.enterView(content);
    }

    private void showMyErrands() {
        Errand[] errands = hub.myPostedErrands(user.getUserId());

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
                paid[nPaid++] = e;
            } else {
                completed[nCompleted++] = e;
            }
        }

        content.getChildren().clear();
        content.getChildren().add(screenHeader("My errands", errands.length + " posted", HubIcons.CLIPBOARD_LIST));
        if (errands.length == 0) {
            content.getChildren().add(emptyState("Nothing posted yet",
                    "Post your first errand and a nearby runner will pick it up."));
            animateContent();
            return;
        }

        // Compact 4-column equal-width overview strip
        GridPane strip = new GridPane();
        strip.setHgap(12);
        strip.getStyleClass().add("summary-strip");
        for (int c = 0; c < 4; c++) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(25.0);
            strip.getColumnConstraints().add(col);
        }
        strip.add(summaryChip("Pending", nPending, HubIcons.CLOCK, "#d97706"), 0, 0);
        strip.add(summaryChip("Active", nAccepted, HubIcons.TRUCK, "#2563eb"), 1, 0);
        strip.add(summaryChip("Needs action", nCompleted + nPaid, HubIcons.WALLET, "#0d9488"), 2, 0);
        strip.add(summaryChip("Closed", nRated, HubIcons.CHECK_CIRCLE, "#0f766e"), 3, 0);
        content.getChildren().add(strip);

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
        final Button[] tabButtons = new Button[stages.length];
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
            tabButtons[i] = tab;
            tabs.getChildren().add(tab);
        }
        int needsActionTab = (nCompleted == 0 && nPaid > 0) ? 3 : 2;
        ((HBox) strip.getChildren().get(0)).setOnMouseClicked(ev -> tabButtons[0].fire());
        ((HBox) strip.getChildren().get(1)).setOnMouseClicked(ev -> tabButtons[1].fire());
        ((HBox) strip.getChildren().get(2)).setOnMouseClicked(ev -> tabButtons[needsActionTab].fire());
        ((HBox) strip.getChildren().get(3)).setOnMouseClicked(ev -> tabButtons[4].fire());
        content.getChildren().add(tabs);

        renderStatusPage(buckets[open], counts[open], hints[open]);
        animateContent();
    }

    private HBox summaryChip(String labelText, int value, String iconPath, String colorHex) {
        Label val = new Label(String.valueOf(value));
        val.getStyleClass().add("summary-chip-value");
        Label lbl = new Label(labelText);
        lbl.getStyleClass().add("summary-chip-label");
        VBox text = new VBox(1, val, lbl);
        HBox chip = new HBox(10, HubIcons.icon(iconPath, 18, colorHex), text);
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.setMaxWidth(Double.MAX_VALUE);
        chip.getStyleClass().add("summary-chip");
        return chip;
    }

    private void renderStatusPage(Errand[] page, int count, String hint) {
        content.getChildren().removeIf(
                node -> node.getStyleClass().contains("card")
                        || node.getStyleClass().contains("empty-state"));
        if (count == 0) {
            content.getChildren().add(emptyState("Nothing here",
                    hint + " Check the other status tabs."));
            return;
        }
        for (int i = 0; i < count; i++) {
            VBox card = errandRow(page[i], true);
            HubMotion.staggerIn(card, i);
            content.getChildren().add(card);
        }
    }

    private boolean isFullyClosed(Errand e) {
        return Errand.STATUS_COMPLETED.equals(e.getStatus())
                && hub.isPaymentMarkedPaid(e.getErrandId())
                && hub.isRated(e.getErrandId());
    }

    /** Multi-errand batch entry form with 2-column responsive cards. */
    private void showPostForm() {
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Post errands", "up to 10 per batch", HubIcons.PLUS_CIRCLE));
        Label hint = muted("Add as many errands as you need, then post them together. "
                + "Runners can organise accepted errands into one route with their planner.");
        content.getChildren().add(hint);

        final int MAX_ROWS = 10;
        final VBox rowsBox = new VBox(12);
        final ErrandEntryRow[] rows = new ErrandEntryRow[MAX_ROWS];
        final int[] rowCount = {0};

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

        addRow.run();

        Button add = new Button("Add another errand", HubIcons.icon(HubIcons.PLUS_CIRCLE, 15, "#0f2926"));
        add.setGraphicTextGap(6);
        add.getStyleClass().add("button-quiet");
        add.setOnAction(ev -> addRow.run());

        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);

        Button post = new Button("Post all errands", HubIcons.icon(HubIcons.CHECK_CIRCLE, 15, "#ffffff"));
        post.setGraphicTextGap(6);
        post.setOnAction(ev -> {
            String[] failures = new String[rowCount[0]];
            int failureCount = 0;
            int okCount = 0;
            for (int i = 0; i < rowCount[0]; i++) {
                try {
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

        HBox buttonRow = new HBox(10, add, post);
        content.getChildren().addAll(rowsBox, error, buttonRow);
        animateContent();
    }

    /** One editable batch card in a clean 2-column grid. */
    private static final class ErrandEntryRow {
        final VBox root = new VBox(10);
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

        ErrandEntryRow(int index, Runnable onRemove) {
            this.number = new Label("Errand #" + index);
            number.getStyleClass().add("label-rowhead");

            category.setPromptText("e.g. Parcel pickup");
            category.getStyleClass().add("field");
            category.setTextFormatter(new javafx.scene.control.TextFormatter<>(change ->
                    change.getControlNewText().length() <= 25 ? change : null));

            description.setPromptText("e.g. Collect parcel at UM Central, deliver to KK12.");
            description.getStyleClass().add("text-area");
            description.setWrapText(true);
            description.setPrefRowCount(2);
            description.setTextFormatter(new javafx.scene.control.TextFormatter<>(change ->
                    change.getControlNewText().length() <= 300 ? change : null));

            date.setPromptText("Date");
            date.getStyleClass().add("field");
            date.setPrefWidth(156);

            payment.setPromptText("1-500");
            payment.getStyleClass().add("field");
            payment.setTextFormatter(new javafx.scene.control.TextFormatter<>(change ->
                    change.getControlNewText().matches("\\d{0,3}(\\.\\d{0,2})?") ? change : null));

            javafx.scene.control.MenuButton pickup = Picker.landmarkPicker("Choose landmark",
                    value -> pickupValue[0] = value);
            pickup.setMaxWidth(Double.MAX_VALUE);
            javafx.scene.control.MenuButton dropoff = Picker.landmarkPickerWithSame("Choose landmark",
                    value -> dropoffValue[0] = value);
            dropoff.setMaxWidth(Double.MAX_VALUE);

            Button remove = new Button("Remove", HubIcons.icon(HubIcons.TRASH, 14, "#b91c1c"));
            remove.setGraphicTextGap(5);
            remove.getStyleClass().add("button-danger-quiet");
            remove.setOnAction(ev -> onRemove.run());

            Region headSpacer = new Region();
            HBox.setHgrow(headSpacer, Priority.ALWAYS);
            HBox cardHead = new HBox(8, HubIcons.icon(HubIcons.PACKAGE, 16, "#0d9488"), number, headSpacer, remove);
            cardHead.setAlignment(Pos.CENTER_LEFT);

            GridPane grid = new GridPane();
            grid.setHgap(16);
            grid.setVgap(10);
            ColumnConstraints col1 = new ColumnConstraints();
            col1.setPercentWidth(58);
            ColumnConstraints col2 = new ColumnConstraints();
            col2.setPercentWidth(42);
            grid.getColumnConstraints().addAll(col1, col2);

            grid.add(countedFieldGroup("Category", category, 20, 25), 0, 0);
            grid.add(fieldGroup("Payment (RM 1-500)", payment), 1, 0);

            VBox descGroup = countedFieldGroup("Description", description, 250, 300);
            GridPane.setColumnSpan(descGroup, 2);
            grid.add(descGroup, 0, 1);

            grid.add(fieldGroup("Pickup location", pickup), 0, 2);
            grid.add(fieldGroup("Drop-off location", dropoff), 1, 2);

            HBox deadlineRow = new HBox(10, date, time.getRoot());
            deadlineRow.setAlignment(Pos.CENTER_LEFT);
            grid.add(fieldGroup("Deadline", deadlineRow), 0, 3);

            VBox urgentBox = new VBox(urgent);
            urgentBox.setAlignment(Pos.BOTTOM_LEFT);
            urgentBox.setPadding(new Insets(18, 0, 6, 0));
            grid.add(urgentBox, 1, 3);

            root.getStyleClass().add("card-batch");
            root.getChildren().addAll(cardHead, grid);
        }

        void renumber(int index) {
            number.setText("Errand #" + index);
        }

        String deadlineText() {
            if (date.getValue() == null) {
                return null;
            }
            return date.getValue() + " " + time.timeText();
        }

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
            user.setName(newName);
            user.setPhotoPath(newPhotoPath);
            sidebarNameLabel.setText(newName);
            refreshSidebarAvatar();
        });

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
        animateContent();
    }

    private void switchRole() {
        try {
            User swapped = hub.switchRole(user.getUserId());
            app.showDashboard(swapped);
        } catch (BusinessRuleException ex) {
            DialogUtil.showBusinessRule(ex);
        }
    }

    /** Redesigned errand card with category/status/route icons and semantic actions. */
    private VBox errandRow(Errand e, boolean requesterActions) {
        VBox row = new VBox(10);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        head.setAlignment(Pos.CENTER_LEFT);
        Label id = new Label(e.getErrandId());
        id.getStyleClass().add("label-rowhead");
        Label chip = new Label(e.getCategory(),
                HubIcons.forCategory(e.getCategory(), 13, "#334155"));
        chip.setGraphicTextGap(5);
        chip.getStyleClass().add("chip-category");
        Label badge = statusBadge(e.getStatus());
        Label urgent = urgentBadge(e);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, chip, badge, urgent, spacer, pay);

        Label desc = new Label(e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(790);

        row.getChildren().addAll(head, desc, metaRow(e));

        if (requesterActions) {
            String s = e.getStatus();
            Button primary = null;
            Label message = null;
            if (Errand.STATUS_ACCEPTED.equals(s)) {
                message = muted("Accepted by " + e.getRunnerId()
                        + " - waiting for the runner to complete it.");
                primary = new Button("Cancel errand", HubIcons.icon(HubIcons.TRASH, 14, "#b91c1c"));
                primary.setGraphicTextGap(6);
                primary.getStyleClass().add("button-danger-quiet");
                primary.setOnAction(ev -> {
                    try {
                        hub.cancelErrand(user.getUserId(), e.getErrandId());
                        showMyErrands();
                    } catch (ErrandNotFoundException | BusinessRuleException ex) {
                        showDialog(ex);
                    }
                });
            } else if (Errand.STATUS_PENDING.equals(s)) {
                message = muted("Waiting for a runner to accept.");
                primary = new Button("Cancel errand", HubIcons.icon(HubIcons.TRASH, 14, "#b91c1c"));
                primary.setGraphicTextGap(6);
                primary.getStyleClass().add("button-danger-quiet");
                primary.setOnAction(ev -> {
                    try {
                        hub.cancelErrand(user.getUserId(), e.getErrandId());
                        showMyErrands();
                    } catch (ErrandNotFoundException | BusinessRuleException ex) {
                        showDialog(ex);
                    }
                });
            } else if (Errand.STATUS_COMPLETED.equals(s)) {
                boolean recorded = hub.isPaymentRecorded(e.getErrandId());
                boolean rated = hub.isRated(e.getErrandId());
                if (!recorded) {
                    primary = new Button("Record payment (RM "
                            + String.format("%.2f", e.getPayment()) + ")",
                            HubIcons.icon(HubIcons.WALLET, 14, "#ffffff"));
                    primary.setGraphicTextGap(6);
                    primary.setOnAction(ev -> {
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
                        primary = new Button("Mark as paid (RM "
                                + String.format("%.2f", e.getPayment()) + ")",
                                HubIcons.icon(HubIcons.CHECK_CIRCLE, 14, "#ffffff"));
                        primary.setGraphicTextGap(6);
                        primary.setOnAction(ev -> {
                            try {
                                hub.markPaid(user.getUserId(), e.getErrandId());
                                showMyErrands();
                            } catch (ErrandNotFoundException | BusinessRuleException ex) {
                                showDialog(ex);
                            }
                        });
                    } else if (!rated) {
                        primary = new Button("Rate runner", HubIcons.icon(HubIcons.STAR, 14, "#ffffff"));
                        primary.setGraphicTextGap(6);
                        primary.setOnAction(ev -> rateDialog(e));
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
            actions.setAlignment(Pos.BOTTOM_RIGHT);
            if (primary != null) {
                actions.getChildren().add(primary);
            }
            if (hub.isChatOpen(e)) {
                Button chat = new Button("Chat with " + e.getRunnerId(),
                        HubIcons.icon(HubIcons.MESSAGE_SQUARE, 14, "#0f766e"));
                chat.setGraphicTextGap(6);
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

    private HBox runnerProfileRow(String runnerId) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);

        User runner = hub.getUserById(runnerId);
        String displayName = (runner != null && runner.getName() != null && !runner.getName().isEmpty())
                ? runner.getName() : runnerId;
        String photoPath = (runner != null) ? runner.getPhotoPath() : "";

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
            }
        }
        StackPane avatarFrame;
        if (!photoLoaded) {
            Label initials = new Label(initialsOf(displayName));
            initials.getStyleClass().add("avatar-initials");
            avatarFrame = new StackPane(avatar, initials);
        } else {
            avatarFrame = new StackPane(avatar);
        }
        avatarFrame.getStyleClass().add("avatar-frame");

        Label name = new Label(displayName);
        name.getStyleClass().add("label-rowhead");

        double average = hub.getRunnerAverageRating(runnerId);
        HBox ratingLine = new HBox(6);
        ratingLine.setAlignment(Pos.CENTER_LEFT);
        HBox stars = StarRating.displayFor((int) Math.round(average), 14);
        Label dot = new Label("\u2022");
        dot.getStyleClass().add("label-muted");
        Label value = new Label(average > 0 ? String.format("%.1f", average) : "new");
        value.getStyleClass().add("label-muted");
        ratingLine.getChildren().addAll(stars, dot, value);

        VBox details = new VBox(2, name, ratingLine);
        row.getChildren().addAll(avatarFrame, details);
        row.setAccessibleText("Runner " + displayName + ", rating "
                + (average > 0 ? String.format("%.1f", average) : "new") + " out of 5");
        return row;
    }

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

    private Label urgentBadge(Errand e) {
        if (!e.isUrgent() || Errand.STATUS_COMPLETED.equals(e.getStatus())
                || Errand.STATUS_CANCELLED.equals(e.getStatus())) {
            return new Label();
        }
        Label badge = new Label("URGENT", HubIcons.icon(HubIcons.ZAP, 12, "#ffffff"));
        badge.setGraphicTextGap(4);
        badge.getStyleClass().addAll("badge", "badge-urgent");
        return badge;
    }

    private Label statusBadge(String status) {
        String color = Errand.STATUS_PENDING.equals(status) ? "#92400e"
                : Errand.STATUS_ACCEPTED.equals(status) ? "#1e40af"
                : Errand.STATUS_CANCELLED.equals(status) ? "#991b1b"
                : "#0f766e";
        Label badge = new Label(status, HubIcons.forStatus(status, 12, color));
        badge.setGraphicTextGap(5);
        badge.getStyleClass().addAll("badge",
                Errand.STATUS_PENDING.equals(status) ? "badge-pending"
                : Errand.STATUS_ACCEPTED.equals(status) ? "badge-accepted"
                : Errand.STATUS_CANCELLED.equals(status) ? "badge-cancelled"
                : "badge-completed");
        return badge;
    }

    private HBox metaRow(Errand e) {
        HBox meta = new HBox(12);
        meta.setAlignment(Pos.CENTER_LEFT);
        meta.getChildren().add(routeItem(e.getPickupLocation(), e.getDropoffLocation()));
        meta.getChildren().add(metaIconItem(HubIcons.CALENDAR, "#ea580c", e.getDeadline()));
        if (e.getRunnerId() != null && !e.getRunnerId().isEmpty()) {
            meta.getChildren().add(metaIconItem(HubIcons.USER, "#0d9488", e.getRunnerId()));
        }
        return meta;
    }

    private HBox routeItem(String pickup, String dropoff) {
        HBox item = new HBox(6);
        item.getStyleClass().add("route-box");
        item.setAlignment(Pos.CENTER_LEFT);
        boolean onSite = Errand.DROP_OFF_SAME.equals(dropoff);
        Label from = new Label(onSite ? pickup + " (on-site)" : pickup,
                HubIcons.icon(HubIcons.MAP_PIN, 13, "#0d9488"));
        from.setGraphicTextGap(5);
        from.getStyleClass().add("meta-text");
        if (onSite) {
            item.getChildren().add(from);
            return item;
        }
        Label to = new Label(dropoff, HubIcons.icon(HubIcons.FLAG, 13, "#0f766e"));
        to.setGraphicTextGap(5);
        to.getStyleClass().add("meta-text");
        item.getChildren().addAll(from, HubIcons.icon(HubIcons.ARROW_RIGHT, 13, "#64748b"), to);
        return item;
    }

    private HBox metaIconItem(String iconPath, String colorHex, String text) {
        HBox item = new HBox(5, HubIcons.icon(iconPath, 13, colorHex));
        item.setAlignment(Pos.CENTER_LEFT);
        Label label = new Label(text);
        label.getStyleClass().add("meta-text");
        item.getChildren().add(label);
        return item;
    }

    private void rateDialog(Errand e) {
        VBox box = new VBox(10);
        box.getStyleClass().add("dialog-card");
        final Integer[] picked = {null};
        StarRating stars = new StarRating(value -> picked[0] = value == 0 ? null : value);
        TextField comment = new TextField();
        comment.setPromptText("Share feedback for the runner (optional)");
        comment.getStyleClass().add("field");
        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);
        error.setAccessibleText("Rating error");
        Button submit = new Button("Submit rating", HubIcons.icon(HubIcons.STAR, 14, "#ffffff"));
        submit.setGraphicTextGap(6);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("button-quiet");
        HBox buttons = new HBox(8, submit, cancel);

        Label title = new Label("Rate runner " + e.getRunnerId());
        title.getStyleClass().add("label-section");

        box.getChildren().addAll(title,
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
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CANCEL);
        dialog.setResult(null);
        Button hidden = (Button) dialog.getDialogPane().lookupButton(javafx.scene.control.ButtonType.CANCEL);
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
                hub.rateRunner(user.getUserId(), e.getErrandId(), picked[0], comment.getText().trim());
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

    private void sizeDialogToContent(javafx.scene.control.Dialog<?> dialog) {
        javafx.stage.Window window = dialog.getDialogPane().getScene() == null
                ? null : dialog.getDialogPane().getScene().getWindow();
        if (window != null) {
            window.sizeToScene();
        }
    }

    private static Label fieldLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("field-label");
        return l;
    }

    private static VBox fieldGroup(String text, javafx.scene.Node field) {
        VBox group = new VBox(4);
        group.getChildren().addAll(fieldLabel(text), field);
        return group;
    }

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
        labelRow.setAlignment(Pos.BASELINE_LEFT);
        VBox group = new VBox(4);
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

    private javafx.stage.Window getWindow() {
        return root.getScene() == null ? null : root.getScene().getWindow();
    }

    private HBox screenHeader(String text, String countText, String iconPath) {
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label(text);
        title.getStyleClass().add("label-section");
        Label count = new Label(countText);
        count.getStyleClass().add("label-count");
        header.getChildren().addAll(HubIcons.icon(iconPath, 20, "#0d9488"), title, count);
        return header;
    }

    private VBox emptyState(String title, String hint) {
        VBox box = new VBox(6);
        box.getStyleClass().add("empty-state");
        HBox headRow = new HBox(8, HubIcons.icon(HubIcons.CLIPBOARD_LIST, 18, "#64748b"));
        headRow.setAlignment(Pos.CENTER_LEFT);
        Label head = new Label(title);
        head.getStyleClass().add("label-rowhead");
        headRow.getChildren().add(head);
        Label body = muted(hint);
        box.getChildren().addAll(headRow, body);
        return box;
    }

    private Label muted(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("label-muted");
        l.setWrapText(true);
        l.setMaxWidth(790);
        return l;
    }
}
