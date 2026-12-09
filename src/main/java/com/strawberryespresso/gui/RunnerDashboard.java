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
import com.strawberryespresso.model.WeeklyReport;

import javafx.animation.FadeTransition;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Runner dashboard: browse open errands, work through assigned errands,
 * plan the day's route, view AI recommendations and check earnings.
 * All actions go through ErrandHubService.
 */
public class RunnerDashboard {

    private final ErrandHubApp app;
    private final ErrandHubService hub;
    private final User user;
    private final BorderPane root = new BorderPane();
    private final VBox content = new VBox(14);
    private Label sidebarNameLabel;
    private StackPane sidebarAvatarBadge;
    private Task<Void> runningTask;
    private Button activeItem;
    private long screenToken;

    public RunnerDashboard(ErrandHubApp app, ErrandHubService hub, User user) {
        this.app = app;
        this.hub = hub;
        this.user = user;
        root.getStyleClass().add("role-runner");
        buildSidebar();
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        root.setCenter(scroll);
        content.setPadding(new Insets(24, 28, 28, 28));
        showAssigned();
    }

    public BorderPane getRoot() {
        return root;
    }

    private void buildSidebar() {
        VBox sidebar = new VBox(6);
        sidebar.getStyleClass().add("sidebar");

        HBox brandRow = new HBox(8, HubIcons.icon(HubIcons.TRUCK, 18, "#93c5fd"));
        Label brand = new Label("Errand Hub");
        brand.getStyleClass().add("sidebar-brand");
        brandRow.getChildren().add(brand);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(brandRow, new Insets(0, 0, 10, 4));

        sidebarAvatarBadge = new StackPane();
        sidebarAvatarBadge.getStyleClass().add("sidebar-avatar");

        sidebarNameLabel = new Label(user.getName());
        sidebarNameLabel.getStyleClass().add("sidebar-user-name");
        Label rolePill = new Label("Runner");
        rolePill.getStyleClass().add("sidebar-role");
        VBox idText = new VBox(1, sidebarNameLabel, rolePill);
        HBox identityCard = new HBox(10, refreshSidebarAvatar(), idText);
        identityCard.getStyleClass().add("sidebar-identity");
        identityCard.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(identityCard, new Insets(0, 0, 10, 0));

        sidebar.getChildren().addAll(brandRow, identityCard);

        addSidebarHeading(sidebar, "FIND WORK");
        activeItem = addItem(sidebar, "My jobs", HubIcons.CLIPBOARD_LIST, this::showAssigned);
        setActiveSidebarItem(activeItem);
        addItem(sidebar, "Plan my day", HubIcons.ROUTE, this::runPlanner);
        addItem(sidebar, "Browse open errands", HubIcons.COMPASS, this::showBrowse);
        addItem(sidebar, "Recommended errands", HubIcons.TARGET, this::runRecommendations);

        addSidebarHeading(sidebar, "ACCOUNT");
        addItem(sidebar, "Profile", HubIcons.USER, this::showProfile);
        addItem(sidebar, "Switch to Requester", HubIcons.ARROW_LEFT_RIGHT, this::switchRole);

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

    private String initialsOf(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) return "?";
        String[] words = trimmed.split("\\s+");
        StringBuilder sb = new StringBuilder();
        sb.append(Character.toUpperCase(words[0].charAt(0)));
        if (words.length > 1) {
            sb.append(Character.toUpperCase(words[words.length - 1].charAt(0)));
        }
        return sb.toString();
    }

    private void showAssigned() {
        Errand[] jobs = hub.myAssignedErrands(user.getUserId());

        Errand[] accepted = new Errand[jobs.length];
        Errand[] awaitingPay = new Errand[jobs.length];
        Errand[] paid = new Errand[jobs.length];
        Errand[] rated = new Errand[jobs.length];
        int nAccepted = 0, nAwaiting = 0, nPaid = 0, nRated = 0;
        for (Errand e : jobs) {
            if (Errand.STATUS_ACCEPTED.equals(e.getStatus())) {
                accepted[nAccepted++] = e;
            } else if (hub.isRated(e.getErrandId())) {
                rated[nRated++] = e;
            } else if (hub.isPaymentMarkedPaid(e.getErrandId())) {
                paid[nPaid++] = e;
            } else {
                awaitingPay[nAwaiting++] = e;
            }
        }

        content.getChildren().clear();
        HBox assignedHeader = screenHeader("My jobs", jobs.length + " jobs", HubIcons.CLIPBOARD_LIST);
        assignedHeader.getChildren().add(reportSpacer());
        Button viewBtn = new Button("View report",
                HubIcons.icon(HubIcons.FILE_TEXT, 14, "#0f766e"));
        viewBtn.setGraphicTextGap(6);
        viewBtn.getStyleClass().add("button-soft");
        viewBtn.setOnAction(ev -> viewLatestReport());
        assignedHeader.getChildren().add(viewBtn);
        Button reportBtn = new Button("Generate report",
                HubIcons.icon(HubIcons.BAR_CHART, 14, "#0f766e"));
        reportBtn.setGraphicTextGap(6);
        reportBtn.getStyleClass().add("button-soft");
        reportBtn.setOnAction(ev -> generateReportPopup());
        assignedHeader.getChildren().add(reportBtn);
        content.getChildren().add(assignedHeader);

        if (jobs.length == 0) {
            content.getChildren().add(emptyState("No jobs yet",
                    "Browse open errands to pick one up, or check the AI recommendations."));
            animateContent();
            return;
        }

        javafx.scene.layout.GridPane strip = new javafx.scene.layout.GridPane();
        strip.setHgap(12);
        strip.getStyleClass().add("summary-strip");
        for (int c = 0; c < 4; c++) {
            javafx.scene.layout.ColumnConstraints col = new javafx.scene.layout.ColumnConstraints();
            col.setPercentWidth(25.0);
            strip.getColumnConstraints().add(col);
        }
        strip.add(summaryChip("Accepted", nAccepted, HubIcons.TRUCK, "#2563eb"), 0, 0);
        strip.add(summaryChip("Awaiting pay", nAwaiting, HubIcons.CLOCK, "#d97706"), 1, 0);
        strip.add(summaryChip("Paid", nPaid, HubIcons.WALLET, "#0d9488"), 2, 0);
        strip.add(summaryChip("Rated", nRated, HubIcons.STAR, "#0f766e"), 3, 0);
        content.getChildren().add(strip);

        HBox tabs = new HBox(8);
        tabs.getStyleClass().add("status-tabs");
        final String[] stages = {"Accepted", "Awaiting payment", "Paid", "Rated"};
        final int[] counts = {nAccepted, nAwaiting, nPaid, nRated};
        final Errand[][] buckets = {accepted, awaitingPay, paid, rated};
        final String[] hints = {
                "Work you have accepted and can mark completed.",
                "Completed - waiting for the requester to pay.",
                "Payment received - earnings updated.",
                "The requester left you a review."};
        int first = 0;
        while (first < stages.length && counts[first] == 0) {
            first++;
        }
        final Button[] tabButtons = new Button[stages.length];
        for (int i = 0; i < stages.length; i++) {
            final int index = i;
            Button tab = new Button(stages[i] + " (" + counts[i] + ")");
            tab.getStyleClass().add("status-tab");
            if (i == first) {
                tab.getStyleClass().add("status-tab-active");
            }
            tab.setOnAction(ev -> {
                for (javafx.scene.Node sibling : tabs.getChildren()) {
                    sibling.getStyleClass().remove("status-tab-active");
                }
                tab.getStyleClass().add("status-tab-active");
                renderStatusPage(buckets[index], counts[index], hints[index]);
            });
            tabButtons[i] = tab;
            tabs.getChildren().add(tab);
        }
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            strip.getChildren().get(i).setOnMouseClicked(ev -> tabButtons[idx].fire());
        }
        content.getChildren().add(tabs);

        renderStatusPage(buckets[first], counts[first], hints[first]);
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
            VBox card = jobRow(page[i]);
            HubMotion.staggerIn(card, i);
            content.getChildren().add(card);
        }
    }

    private javafx.scene.control.MenuButton modePicker(String currentMode, Runnable onModeChange) {
        javafx.scene.control.MenuButton picker =
                Picker.stringPicker(currentMode, hub.getTravelModes(), choice -> {
                    try {
                        hub.setTravelMode(choice);
                    } catch (InvalidInputException ex) {
                    }
                    if (onModeChange != null) onModeChange.run();
                });
        picker.setGraphic(HubIcons.forTravelMode(currentMode, 14, "#0f766e"));
        picker.setGraphicTextGap(8);
        picker.getStyleClass().add("button-quiet");
        picker.setAccessibleText("Choose how you travel around campus");
        return picker;
    }

    private void runPlanner() {
        if (runningTask != null && runningTask.isRunning()) {
            return;
        }
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Plan my day", "AI route order", HubIcons.ROUTE));
        Label working = new Label("Detecting your location and planning your route...",
                HubIcons.icon(HubIcons.CPU, 15, "#0d9488"));
        working.setGraphicTextGap(8);
        working.getStyleClass().add("label-muted");
        HubMotion.pulseLoading(working.getGraphic());
        content.getChildren().add(working);

        final long planToken = ++screenToken;
        String runnerId = user.getUserId();
        runningTask = new Task<>() {
            @Override
            protected Void call() {
                final PlannerSchedule plan = hub.planMyRunJobs(runnerId);
                javafx.application.Platform.runLater(() -> {
                    if (planToken == screenToken) {
                        renderPlan(plan);
                    }
                });
                return null;
            }
        };
        runningTask.setOnFailed(ev -> javafx.application.Platform.runLater(() -> {
            if (planToken == screenToken) {
                renderPlanError(runningTask.getException());
            }
        }));
        new Thread(runningTask).start();
    }

    private void renderPlan(PlannerSchedule plan) {
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Plan my day",
                plan.getErrandCount() + " jobs \u00b7 " + plan.getActionCount() + " actions \u00b7 ~"
                        + PlannerSchedule.durationText(totalPlanMinutes(plan)), HubIcons.ROUTE));
        if (plan.getErrandCount() == 0) {
            content.getChildren().add(emptyState("No active jobs to plan",
                    "Accept an errand first - browse open errands to pick one up."));
            animateContent();
            return;
        }

        // AI route summary banner
        VBox banner = new VBox(8);
        banner.getStyleClass().add("ai-banner");
        HBox topRow = new HBox(10);
        topRow.setAlignment(Pos.CENTER_LEFT);
        Label origin = new Label("Starting from " + plan.getOrigin()
                + (plan.getOriginNote().isEmpty() ? "" : " - " + plan.getOriginNote()),
                HubIcons.icon(HubIcons.MAP_PIN, 15, "#0d9488"));
        origin.setGraphicTextGap(6);
        origin.setWrapText(true);
        origin.getStyleClass().add("label-rowhead");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        topRow.getChildren().addAll(origin, sp, modePicker(hub.getTravelMode(), this::runPlanner));
        banner.getChildren().add(topRow);

        HBox statusRow = new HBox(8);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        Label aiBadge = new Label(
                plan.isAiUsed() ? "AI-optimised sequence" : "Deadline fallback (AI offline)",
                HubIcons.icon(HubIcons.CPU, 13, "#0f766e"));
        aiBadge.setGraphicTextGap(5);
        aiBadge.getStyleClass().add("label-count");
        statusRow.getChildren().add(aiBadge);

        if (plan.getConflictCount() == 0) {
            Label ok = new Label("No deadline conflicts detected.",
                    HubIcons.icon(HubIcons.CHECK_CIRCLE, 14, "#0f766e"));
            ok.setGraphicTextGap(5);
            ok.getStyleClass().add("label-status");
            statusRow.getChildren().add(ok);
        }
        banner.getChildren().add(statusRow);
        content.getChildren().add(banner);

        String[] instructions = plan.getInstructions();
        for (int s = 0; s < instructions.length; s++) {
            content.getChildren().add(planStep(s + 1, instructions[s]));
        }

        Errand[] myJobs = hub.myAssignedErrands(user.getUserId());
        int[] assignment = plan.getActionAssignment();
        for (int i = 0; i < plan.getErrandCount(); i++) {
            if (i == 0 || assignment[i] != assignment[i - 1]) {
                content.getChildren().add(actionHeader(plan, i, assignment[i]));
            }
            VBox card = planRow(plan, i, myJobs);
            HubMotion.staggerIn(card, i);
            content.getChildren().add(card);
            if (i + 1 < plan.getErrandCount() && assignment[i + 1] != assignment[i]) {
                content.getChildren().add(legLine(plan, i));
            }
        }
        animateContent();
    }

    private double totalPlanMinutes(PlannerSchedule plan) {
        double total = 0;
        for (int i = 0; i < plan.getErrandCount(); i++) {
            total += plan.getEstimatedMinutes()[i];
        }
        return total;
    }

    private HBox planStep(int number, String text) {
        HBox step = new HBox(10);
        step.getStyleClass().add("plan-step");
        Label num = new Label(String.valueOf(number));
        num.getStyleClass().add("plan-step-number");
        Label body = new Label(text);
        body.getStyleClass().add("plan-step-text");
        body.setWrapText(true);
        body.setMaxWidth(760);
        HBox.setHgrow(body, Priority.ALWAYS);
        step.getChildren().addAll(num, body);
        step.setAccessibleText("Step " + number + ": " + text);
        return step;
    }

    private HBox actionHeader(PlannerSchedule plan, int firstRow, int action) {
        Errand first = findById(hub.myAssignedErrands(user.getUserId()),
                plan.getOrderedErrandIds()[firstRow]);

        int count = 0;
        double minutes = 0;
        double finish = 0;
        for (int i = 0; i < plan.getErrandCount(); i++) {
            if (plan.getActionAssignment()[i] == action) {
                count++;
                minutes += plan.getEstimatedMinutes()[i];
                finish = Math.max(finish, plan.getFinishMinutes()[i]);
            }
        }

        HBox head = new HBox(10);
        head.getStyleClass().add("plan-action-header");
        head.setAlignment(Pos.CENTER_LEFT);
        Region dot = new Region();
        dot.getStyleClass().add("timeline-dot");
        String stop = first == null ? "stop" : first.getPickupLocation();
        Label title = new Label("Action " + (action + 1) + " \u2014 " + stop);
        title.getStyleClass().add("label-rowhead");
        Label chip = new Label(count + (count == 1 ? " errand \u00b7 " : " errands \u00b7 ")
                + "~" + PlannerSchedule.durationText(minutes));
        chip.getStyleClass().add("label-count");
        Label done = new Label("done by ~" + PlannerSchedule.clockText(finish),
                HubIcons.icon(HubIcons.CLOCK, 13, "#475569"));
        done.setGraphicTextGap(5);
        done.getStyleClass().add("label-muted");
        head.getChildren().addAll(dot, title, chip, done);
        return head;
    }

    private HBox legLine(PlannerSchedule plan, int fromRow) {
        HBox leg = new HBox(8);
        leg.getStyleClass().add("plan-leg");
        leg.setAlignment(Pos.CENTER_LEFT);
        Errand next = findById(hub.myAssignedErrands(user.getUserId()),
                plan.getOrderedErrandIds()[fromRow + 1]);
        String legText = "~" + PlannerSchedule.durationText(plan.getTravelLegMinutes()[fromRow + 1])
                + " " + hub.getTravelMode().toLowerCase() + " to "
                + (next == null ? "next pickup" : next.getPickupLocation());
        Label text = new Label(legText);
        text.getStyleClass().add("meta-text");
        leg.getChildren().addAll(
                HubIcons.forTravelMode(hub.getTravelMode(), 14, "#0d9488"),
                HubIcons.icon(HubIcons.ARROW_RIGHT, 13, "#64748b"),
                text);
        return leg;
    }

    private void renderPlanError(Throwable t) {
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Plan my day", "error", HubIcons.ROUTE));
        content.getChildren().add(muted(t == null
                ? "Planning failed." : "Planning failed: " + t.getMessage()));
    }

    private VBox planRow(PlannerSchedule plan, int i, Errand[] myJobs) {
        String errandId = plan.getOrderedErrandIds()[i];
        Errand e = findById(myJobs, errandId);
        VBox row = new VBox(8);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        head.setAlignment(Pos.CENTER_LEFT);
        Label rank = new Label("#" + (i + 1) + " " + errandId);
        rank.getStyleClass().add("label-rowhead");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Label estimate = new Label("~" + PlannerSchedule.durationText(plan.getEstimatedMinutes()[i]),
                HubIcons.icon(HubIcons.CLOCK, 13, "#134e4a"));
        estimate.setGraphicTextGap(5);
        estimate.getStyleClass().add("label-price");

        if (e != null) {
            Label chip = new Label(e.getCategory(),
                    HubIcons.forCategory(e.getCategory(), 13, "#334155"));
            chip.setGraphicTextGap(5);
            chip.getStyleClass().add("chip-category");
            head.getChildren().addAll(rank, chip, urgentBadge(e), gap, estimate);
        } else {
            head.getChildren().addAll(rank, gap, estimate);
        }
        row.getChildren().add(head);

        if (e != null) {
            Label desc = new Label(e.getDescription());
            desc.getStyleClass().add("errand-desc");
            desc.setWrapText(true);
            desc.setMaxWidth(790);
            row.getChildren().add(desc);

            HBox meta = new HBox(12);
            meta.setAlignment(Pos.CENTER_LEFT);
            meta.getChildren().add(routeItem(e.getPickupLocation(), e.getDropoffLocation()));
            meta.getChildren().add(metaIconItem(HubIcons.CALENDAR, "#ea580c", e.getDeadline()));
            row.getChildren().add(meta);
        }

        String conflict = plan.getConflictFlags()[i];
        if (conflict != null) {
            HBox warnBox = new HBox(8, HubIcons.icon(HubIcons.ALERT_TRIANGLE, 15, "#b91c1c"));
            warnBox.getStyleClass().add("conflict-banner");
            warnBox.setAlignment(Pos.CENTER_LEFT);
            Label warn = new Label(conflict);
            warn.getStyleClass().add("label-danger");
            warn.setWrapText(true);
            warn.setMaxWidth(740);
            warnBox.getChildren().add(warn);
            row.getChildren().add(warnBox);
        }

        row.setAccessibleText("Job " + (i + 1) + " of " + plan.getErrandCount()
                + ": " + errandId + ", about "
                + PlannerSchedule.durationText(plan.getEstimatedMinutes()[i])
                + (conflict == null ? "" : ", conflict: " + conflict)
                + (e == null ? "" : ", deadline " + e.getDeadline()));
        return row;
    }

    private Errand findById(Errand[] list, String errandId) {
        if (list == null) return null;
        for (int i = 0; i < list.length; i++) {
            if (list[i].getErrandId().equals(errandId)) return list[i];
        }
        return null;
    }

    private void runRecommendations() {
        runRecommendations(null);
    }

    private void runRecommendations(String originOverride) {
        if (runningTask != null && runningTask.isRunning()) {
            return;
        }
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Recommended errands", "AI smart matching", HubIcons.TARGET));
        Label working = new Label(originOverride == null
                ? "Detecting your location, then ranking errands..."
                : "Ranking errands from " + originOverride + "...",
                HubIcons.icon(HubIcons.CPU, 15, "#0d9488"));
        working.setGraphicTextGap(8);
        working.getStyleClass().add("label-muted");
        HubMotion.pulseLoading(working.getGraphic());
        content.getChildren().add(working);

        String runnerId = user.getUserId();
        final String override = originOverride;
        runningTask = new Task<>() {
            @Override
            protected Void call() {
                MatchResult[] ranked;
                try {
                    ranked = (override == null)
                            ? hub.recommendErrands(runnerId)
                            : hub.recommendErrands(runnerId, override);
                } catch (BusinessRuleException | InvalidInputException ex) {
                    ranked = new MatchResult[0];
                    final MatchResult[] failureRanked = ranked;
                    final String message = ex.getMessage();
                    javafx.application.Platform.runLater(() -> renderRecommendations(failureRanked, message));
                    return null;
                }
                final MatchResult[] finalRanked = ranked;
                javafx.application.Platform.runLater(() -> renderRecommendations(finalRanked, null));
                return null;
            }
        };
        new Thread(runningTask).start();
    }

    private void renderRecommendations(MatchResult[] ranked, String errorMessage) {
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Recommended errands",
                "top " + ranked.length + " matched for you", HubIcons.TARGET));
        content.getChildren().add(locationRow(errorMessage));

        if (errorMessage != null) {
            Label error = new Label(errorMessage);
            error.getStyleClass().add("label-error");
            error.setWrapText(true);
            content.getChildren().add(error);
            animateContent();
            return;
        }
        if (ranked.length == 0) {
            content.getChildren().add(emptyState("No recommendations right now",
                    "No open errands match at the moment. Browse open errands to see everything."));
            animateContent();
            return;
        }
        for (int i = 0; i < ranked.length; i++) {
            VBox card = recommendRow(ranked[i], i + 1);
            HubMotion.staggerIn(card, i);
            content.getChildren().add(card);
        }
        animateContent();
    }

    private VBox locationRow(String errorMessage) {
        VBox box = new VBox(10);
        box.getStyleClass().add("ai-banner");

        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        String origin = hub.getLastOrigin();
        String note = hub.getLastOriginNote();
        Label from = new Label("Ranked from " + (origin.isEmpty() ? "-" : origin)
                + " by " + hub.getTravelMode().toLowerCase(),
                HubIcons.icon(HubIcons.MAP_PIN, 15, "#0d9488"));
        from.setGraphicTextGap(6);
        from.getStyleClass().add("label-rowhead");
        Label noteLabel = new Label(errorMessage != null ? errorMessage : (note.isEmpty() ? "" : note));
        noteLabel.getStyleClass().add("label-muted");
        noteLabel.setWrapText(true);
        row.getChildren().addAll(from, noteLabel);
        box.getChildren().add(row);

        if (errorMessage == null) {
            javafx.scene.control.MenuButton picker =
                    Picker.landmarkPickerWithClear("Detected automatically",
                            choice -> runRecommendations(choice));
            picker.getStyleClass().add("button-quiet");
            picker.setAccessibleText("Rank errands from a different campus location");
            javafx.scene.control.MenuButton modes =
                    modePicker(hub.getTravelMode(), () -> runRecommendations(null));
            HBox controls = new HBox(8, picker, modes);
            controls.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(controls);
        }
        return box;
    }

    private VBox recommendRow(MatchResult m, int rank) {
        Errand e = m.getErrand();
        VBox row = new VBox(10);
        row.getStyleClass().add(rank == 1 ? "card-highlight" : "card");

        HBox head = new HBox(8);
        head.setAlignment(Pos.CENTER_LEFT);
        Label rankLabel = new Label("#" + rank + " " + e.getErrandId());
        rankLabel.getStyleClass().add("label-rowhead");
        Label scorePill = new Label(Math.round(m.getScore()) + "/100 match");
        scorePill.getStyleClass().add(rank == 1 ? "match-score-top" : "match-score-pill");
        Label chip = new Label(e.getCategory(),
                HubIcons.forCategory(e.getCategory(), 13, "#334155"));
        chip.setGraphicTextGap(5);
        chip.getStyleClass().add("chip-category");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(rankLabel, scorePill, chip, urgentBadge(e), spacer, pay);

        Label desc = new Label(e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(790);

        HBox whyBox = new HBox(8, HubIcons.icon(HubIcons.CPU, 15, "#0f766e"));
        whyBox.getStyleClass().add("ai-callout");
        whyBox.setAlignment(Pos.CENTER_LEFT);
        Label why = new Label(m.getExplanation());
        why.setWrapText(true);
        why.setMaxWidth(740);
        why.getStyleClass().add("label-status");
        whyBox.getChildren().add(why);

        row.getChildren().addAll(head, desc, metaRow(e), whyBox);

        HBox buttons = new HBox(8);
        buttons.setAlignment(Pos.BOTTOM_RIGHT);
        Button accept = new Button("Accept errand", HubIcons.icon(HubIcons.CHECK_CIRCLE, 14, "#ffffff"));
        accept.setGraphicTextGap(6);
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
        buttons.getChildren().add(accept);
        row.getChildren().add(buttons);
        return row;
    }

    private static final int BROWSE_PAGE_SIZE = 10;
    private Errand[] browseResults = new Errand[0];
    private int browsePage = 1;

    private void showBrowse() {
        content.getChildren().clear();
        browsePage = 1;
        Errand[] all = searchErrands("", "", "", null, false);
        content.getChildren().add(screenHeader("Browse open errands", all.length + " open", HubIcons.COMPASS));

        TextField keyword = new TextField();
        keyword.setPromptText("Search keyword (e.g. parcel, lunch)");
        keyword.getStyleClass().add("field");
        keyword.setPrefWidth(220);

        StackPane keywordBox = new StackPane(keyword, HubIcons.icon(HubIcons.SEARCH, 15, "#64748b"));
        keywordBox.getStyleClass().add("icon-field-holder");
        StackPane.setAlignment(keywordBox.getChildren().get(1), Pos.CENTER_RIGHT);
        StackPane.setMargin(keywordBox.getChildren().get(1), new Insets(0, 10, 0, 0));

        TextField minPay = new TextField();
        minPay.setPromptText("Min RM");
        minPay.getStyleClass().add("field");
        minPay.setMaxWidth(90);
        TextField maxPay = new TextField();
        maxPay.setPromptText("Max RM");
        maxPay.getStyleClass().add("field");
        maxPay.setMaxWidth(90);
        for (TextField payField : new TextField[]{minPay, maxPay}) {
            payField.setTextFormatter(new javafx.scene.control.TextFormatter<>(change ->
                    change.getControlNewText().matches("\\d{0,3}(\\.\\d{0,2})?") ? change : null));
        }

        final String[] pickupValue = {null};
        javafx.scene.control.MenuButton pickup = Picker.landmarkPickerWithClear("Any location",
                value -> pickupValue[0] = value);
        pickup.getStyleClass().add("field");
        pickup.setMaxWidth(210);
        javafx.scene.control.CheckBox urgentOnly = new javafx.scene.control.CheckBox("Urgent only");

        Button search = new Button("Search", HubIcons.icon(HubIcons.SEARCH, 14, "#ffffff"));
        search.setGraphicTextGap(6);
        search.setOnAction(ev -> renderBrowseResults(searchErrands(keyword.getText(),
                minPay.getText(), maxPay.getText(), pickupValue[0], urgentOnly.isSelected())));

        VBox filterCard = new VBox(8);
        filterCard.getStyleClass().add("card");
        HBox filters = new HBox(8, keywordBox, minPay, maxPay, pickup, urgentOnly, search);
        filters.setAlignment(Pos.CENTER_LEFT);
        filterCard.getChildren().add(filters);
        content.getChildren().add(filterCard);

        renderBrowseResults(all);
        animateContent();
    }

    private Errand[] searchErrands(String keyword, String minPay, String maxPay,
                                    String pickup, boolean urgentOnly) {
        double min = 0, max = 0;
        try {
            if (!minPay.trim().isEmpty()) min = Double.parseDouble(minPay.trim());
        } catch (NumberFormatException ignored) { }
        try {
            if (!maxPay.trim().isEmpty()) max = Double.parseDouble(maxPay.trim());
        } catch (NumberFormatException ignored) { }
        return hub.searchErrands(keyword, min, max, pickup, urgentOnly, user.getUserId());
    }

    private void renderBrowseResults(Errand[] results) {
        content.getChildren().removeIf(node -> "browse-result".equals(node.getId()));
        browseResults = results;
        browsePage = 1;
        if (results.length == 0) {
            VBox none = emptyState("Nothing matches those filters",
                    "Clear or adjust your filters and search again.");
            none.setId("browse-result");
            content.getChildren().add(none);
            return;
        }
        renderBrowsePage();
    }

    private void renderBrowsePage() {
        content.getChildren().removeIf(node -> "browse-result".equals(node.getId()));

        int totalPages = (browseResults.length + BROWSE_PAGE_SIZE - 1) / BROWSE_PAGE_SIZE;
        if (browsePage > totalPages) browsePage = totalPages;

        int from = (browsePage - 1) * BROWSE_PAGE_SIZE;
        int to = Math.min(from + BROWSE_PAGE_SIZE, browseResults.length);
        for (int i = from; i < to; i++) {
            VBox row = browseRow(browseResults[i]);
            row.setId("browse-result");
            content.getChildren().add(row);
        }

        if (totalPages > 1) {
            content.getChildren().add(buildPager(totalPages));
        }
    }

    private HBox buildPager(int totalPages) {
        Button prev = new Button();
        prev.setGraphic(HubIcons.icon(HubIcons.CHEVRON_LEFT, 15, "#0f2926"));
        prev.setAccessibleText("Previous page");
        prev.getStyleClass().add("pager-button");
        prev.setDisable(browsePage <= 1);

        Button next = new Button();
        next.setGraphic(HubIcons.icon(HubIcons.CHEVRON_RIGHT, 15, "#0f2926"));
        next.setAccessibleText("Next page");
        next.getStyleClass().add("pager-button");
        next.setDisable(browsePage >= totalPages);

        Label pageLabel = new Label("Page " + browsePage + " of " + totalPages);
        pageLabel.getStyleClass().add("pager-label");

        prev.setOnAction(ev -> {
            if (browsePage > 1) {
                browsePage--;
                renderBrowsePage();
            }
        });
        next.setOnAction(ev -> {
            if (browsePage < totalPages) {
                browsePage++;
                renderBrowsePage();
            }
        });

        HBox pager = new HBox(12, prev, pageLabel, next);
        pager.setId("browse-result");
        pager.getStyleClass().add("pager");
        return pager;
    }

    private Region reportSpacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private void generateReportPopup() {
        if (runningTask != null && runningTask.isRunning()) {
            return;
        }

        javafx.scene.control.Dialog<Void> waitDialog = new javafx.scene.control.Dialog<>();
        waitDialog.setTitle("Weekly report");
        if (getWindow() != null) {
            waitDialog.initOwner(getWindow());
        }
        VBox waiting = new VBox(8);
        waiting.getStyleClass().add("dialog-card");
        Label working = new Label("Generating your weekly report...",
                HubIcons.icon(HubIcons.BAR_CHART, 16, "#0d9488"));
        working.setGraphicTextGap(8);
        working.getStyleClass().add("label-muted");
        waiting.getChildren().add(working);
        waitDialog.getDialogPane().setContent(waiting);
        waitDialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        javafx.scene.control.ButtonType cancelType = javafx.scene.control.ButtonType.CANCEL;
        waitDialog.getDialogPane().getButtonTypes().add(cancelType);

        final boolean[] cancelled = {false};
        final WeeklyReport[] result = new WeeklyReport[1];
        waitDialog.setOnCloseRequest(ev -> cancelled[0] = true);
        final javafx.scene.control.Dialog<Void> waitRef = waitDialog;
        final String runnerId = user.getUserId();

        runningTask = new Task<Void>() {
            @Override
            protected Void call() {
                try {
                    result[0] = hub.generateWeeklyReport(runnerId);
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
                javafx.application.Platform.runLater(waitRef::close);
                return null;
            }
        };
        runningTask.setOnFailed(ev -> javafx.application.Platform.runLater(() -> {
            waitRef.close();
            Throwable t = runningTask.getException();
            DialogUtil.showBusinessRule(t instanceof BusinessRuleException
                    ? (BusinessRuleException) t
                    : new BusinessRuleException("Report generation failed: "
                            + (t == null ? "unknown error" : t.getMessage())));
        }));
        new Thread(runningTask).start();
        waitDialog.showAndWait();
        if (!cancelled[0] && result[0] != null) {
            if (result[0].isUnchanged()) {
                showNoChangesNotice();
            } else {
                openReportInBrowser(result[0]);
            }
            showAssigned();
        }
    }

    private void showNoChangesNotice() {
        javafx.scene.control.Dialog<Void> notice = new javafx.scene.control.Dialog<>();
        notice.setTitle("Weekly report");
        notice.setHeaderText("No changes detected. Generation stopped");
        VBox body = new VBox(8);
        body.getStyleClass().add("dialog-card");
        Label text = new Label("Nothing new was completed, paid or rated since the "
                + "stored report, so nothing was regenerated (no AI call).");
        text.getStyleClass().add("label-muted");
        text.setWrapText(true);
        text.setMaxWidth(360);
        body.getChildren().add(text);
        notice.getDialogPane().setContent(body);
        notice.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        if (getWindow() != null) {
            notice.initOwner(getWindow());
        }
        notice.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
        Button close = (Button) notice.getDialogPane().lookupButton(javafx.scene.control.ButtonType.CLOSE);
        if (close != null) {
            close.setDefaultButton(true);
        }
        notice.getDialogPane().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                ev.consume();
            }
        });
        notice.showAndWait();
    }

    private void viewLatestReport() {
        try {
            WeeklyReport r = hub.loadLatestReport(user.getUserId());
            if (r != null) {
                openReportInBrowser(r);
            }
        } catch (BusinessRuleException ex) {
            DialogUtil.showBusinessRule(ex);
        }
    }

    private void openReportInBrowser(WeeklyReport r) {
        String path = com.strawberryespresso.fileio.TextFileUtil.resolve(
                "reports/report_" + r.getRunnerId() + "_" + r.getWeekStart() + ".html");
        java.nio.file.Path filePath = java.nio.file.Paths.get(path);
        if (!java.nio.file.Files.exists(filePath)) {
            DialogUtil.showBusinessRule(new BusinessRuleException(
                    "No HTML report file found yet. Click 'Generate report' first to create it."));
            return;
        }
        try {
            java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
            if (java.awt.Desktop.isDesktopSupported()
                    && desktop.isSupported(java.awt.Desktop.Action.BROWSE)) {
                desktop.browse(filePath.toUri());
                return;
            }
        } catch (Exception ignored) {
        }
        javafx.scene.control.Alert fallback = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.INFORMATION);
        fallback.setTitle("Report saved");
        fallback.setHeaderText("Open this file in your browser:");
        fallback.setContentText(path);
        fallback.initOwner(getWindow());
        fallback.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        fallback.show();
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

        var assigned = hub.myAssignedErrands(user.getUserId());
        int paidCount = 0;
        for (int i = 0; i < assigned.length; i++) {
            if (hub.isPaymentMarkedPaid(assigned[i].getErrandId())) paidCount++;
        }
        RunnerProfileView.EarningRecord[] records = new RunnerProfileView.EarningRecord[paidCount];
        double totalEarnings = 0.0;
        int n = 0;

        for (int i = 0; i < assigned.length; i++) {
            var e = assigned[i];
            if (hub.isPaymentMarkedPaid(e.getErrandId())) {
                var p = hub.getPaymentForErrand(e.getErrandId());
                double amount = (p != null) ? p.getAmount() : e.getPayment();
                totalEarnings += amount;
                records[n++] = new RunnerProfileView.EarningRecord(
                        e.getErrandId(),
                        e.getDescription(),
                        e.isOnSite() ? e.getPickupLocation() + " (on-site)"
                                : e.getPickupLocation() + " -> " + e.getDropoffLocation(),
                        amount
                );
            }
        }

        profileView.updateEarnings(totalEarnings, records, n);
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

    private VBox jobRow(Errand e) {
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
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, chip, badge, urgentBadge(e), spacer, pay);

        Label desc = new Label(e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(790);

        row.getChildren().addAll(head, desc, metaRow(e));

        Label message = null;
        Button primary = null;
        Button seeRating = null;
        String s = e.getStatus();
        if (Errand.STATUS_ACCEPTED.equals(s)) {
            primary = new Button("Mark completed", HubIcons.icon(HubIcons.CHECK_CIRCLE, 14, "#ffffff"));
            primary.setGraphicTextGap(6);
            primary.setOnAction(ev -> {
                try {
                    hub.completeErrand(user.getUserId(), e.getErrandId());
                    showAssigned();
                } catch (ErrandNotFoundException | BusinessRuleException ex) {
                    DialogUtil.showBusinessRule((BusinessRuleException) ex);
                }
            });
        } else if (Errand.STATUS_COMPLETED.equals(s)) {
            boolean recorded = hub.isPaymentRecorded(e.getErrandId());
            if (!recorded) {
                message = muted("Completed - waiting for payment (RM "
                        + String.format("%.2f", e.getPayment()) + ").");
            } else {
                boolean paid = hub.isPaymentMarkedPaid(e.getErrandId());
                message = muted(paid
                        ? "Paid (RM " + String.format("%.2f", e.getPayment()) + ") - earnings updated."
                        : "Payment recorded (RM " + String.format("%.2f", e.getPayment()) + "), not marked paid yet.");
            }
            if (hub.isRated(e.getErrandId())) {
                seeRating = new Button("See rating", HubIcons.icon(HubIcons.STAR, 14, "#ffffff"));
                seeRating.setGraphicTextGap(6);
                seeRating.setOnAction(ev -> showRatingDialog(e));
            }
        }
        if (message != null) {
            row.getChildren().add(message);
        }
        HBox actions = new HBox(8);
        actions.setAlignment(Pos.BOTTOM_RIGHT);
        if (primary != null) {
            actions.getChildren().add(primary);
        }
        if (hub.isChatOpen(e)) {
            actions.getChildren().add(chatButton(e));
        }
        if (seeRating != null) {
            actions.getChildren().add(seeRating);
        }
        if (!actions.getChildren().isEmpty()) {
            row.getChildren().add(actions);
        }
        return row;
    }

    private Button chatButton(Errand e) {
        Button chat = new Button("Chat", HubIcons.icon(HubIcons.MESSAGE_SQUARE, 14, "#0f766e"));
        chat.setGraphicTextGap(6);
        chat.getStyleClass().add("button-soft");
        chat.setOnAction(ev -> new ChatDialog(hub, user, e, getWindow()).show());
        return chat;
    }

    private void showRatingDialog(Errand e) {
        Rating r = hub.ratingFor(e.getErrandId());
        if (r == null) {
            return;
        }

        VBox box = new VBox(8);
        box.getStyleClass().add("dialog-card");
        Label heading = new Label("Rating for " + e.getErrandId());
        heading.getStyleClass().add("label-section");
        Label from = new Label("From " + e.getRequesterId());
        from.getStyleClass().add("label-muted");

        HBox ratingLine = new HBox(8, StarRating.displayFor(r.getStars(), 18),
                muted(r.getStars() + ".0 stars"));
        ratingLine.setAlignment(Pos.CENTER_LEFT);

        box.getChildren().addAll(heading, from, ratingLine);
        Label comment = new Label(r.getComment() == null || r.getComment().isEmpty()
                ? "(no comment)" : r.getComment());
        comment.getStyleClass().add("label-muted");
        comment.setWrapText(true);
        comment.setMaxWidth(384);
        box.getChildren().add(comment);

        javafx.scene.control.Dialog<Void> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Rating");
        if (getWindow() != null) {
            dialog.initOwner(getWindow());
        }
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private VBox browseRow(Errand e) {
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
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, chip, badge, urgentBadge(e), spacer, pay);

        Label desc = new Label(e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(790);

        row.getChildren().addAll(head, desc, metaRow(e));

        Button accept = new Button("Accept", HubIcons.icon(HubIcons.CHECK_CIRCLE, 14, "#ffffff"));
        accept.setGraphicTextGap(6);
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

        HBox buttons = new HBox(8, accept);
        buttons.setAlignment(Pos.BOTTOM_RIGHT);
        row.getChildren().add(buttons);
        return row;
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
        meta.getChildren().add(metaIconItem(HubIcons.USER, "#0d9488", e.getRequesterId()));
        return meta;
    }

    private HBox metaIconItem(String iconPath, String colorHex, String text) {
        HBox item = new HBox(5, HubIcons.icon(iconPath, 13, colorHex));
        item.setAlignment(Pos.CENTER_LEFT);
        Label label = new Label(text);
        label.getStyleClass().add("meta-text");
        item.getChildren().add(label);
        return item;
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

    private javafx.stage.Window getWindow() {
        return root.getScene() == null ? null : root.getScene().getWindow();
    }

    private HBox screenHeader(String text, String countText, String iconPath) {
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label titleLabel = new Label(text);
        titleLabel.getStyleClass().add("label-section");
        Label count = new Label(countText);
        count.getStyleClass().add("label-count");
        header.getChildren().addAll(HubIcons.icon(iconPath, 20, "#0d9488"), titleLabel, count);
        return header;
    }

    private VBox emptyState(String titleText, String hint) {
        VBox box = new VBox(6);
        box.getStyleClass().add("empty-state");
        HBox headRow = new HBox(8, HubIcons.icon(HubIcons.CLIPBOARD_LIST, 18, "#64748b"));
        headRow.setAlignment(Pos.CENTER_LEFT);
        Label head = new Label(titleText);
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
