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
 * Runner dashboard: browse open errands, work
 * through assigned errands (accept / start / complete), plan the day's
 * route and check earnings. All actions go through ErrandHubService.
 */
public class RunnerDashboard {

    private final ErrandHubApp app;
    private final ErrandHubService hub;
    private final User user;
    private final BorderPane root = new BorderPane();
    private final VBox content = new VBox(12);
    private Label roleLabel;
    private Task<Void> runningTask; // only one AI call at a time
    private Button activeItem; // sidebar item of the current screen
    private long screenToken; // bumped on screen switch; guards stale renders

    public RunnerDashboard(ErrandHubApp app, ErrandHubService hub, User user) {
        this.app = app;
        this.hub = hub;
        this.user = user;
        buildSidebar();
        root.setCenter(new ScrollPane(content));
        // fuller gutters: the window is opened maximized and cards grow
        // with it, so 24px sides keep the content off the sidebar edge
        content.setPadding(new Insets(24));
        showAssigned();
    }

    public BorderPane getRoot() {
        return root;
    }

    private void buildSidebar() {
        VBox sidebar = new VBox(8);
        sidebar.getStyleClass().add("sidebar");

        Label brand = new Label("Errand Hub");
        brand.getStyleClass().add("sidebar-brand");
        roleLabel = new Label(user.getName() + " - Runner");
        roleLabel.getStyleClass().add("sidebar-role");
        sidebar.getChildren().addAll(brand, roleLabel);
        addSidebarHeading(sidebar, "FIND WORK");
        activeItem = addItem(sidebar, "My jobs", this::showAssigned);
        addItem(sidebar, "Plan my day", this::runPlanner);
        addItem(sidebar, "Browse open errands", this::showBrowse);
        addItem(sidebar, "Recommended errands", this::runRecommendations);
        addSidebarHeading(sidebar, "ACCOUNT");
        addItem(sidebar, "Profile", this::showProfile);
        addItem(sidebar, "Switch to Requester", () -> switchRole());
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

    /** My jobs as one page per stage: chip tabs under the header pick
     *  the stage (accepted work, awaiting payment, paid, rated), and
     *  the page lists only that stage's jobs. The default tab is the
     *  first stage that has jobs. Cancelled errands never appear - the
     *  backend clears the runner when an errand is cancelled. */
    private void showAssigned() {
        Errand[] jobs = hub.myAssignedErrands(user.getUserId());

        // plain-array buckets by lifecycle stage (course rule: no Collections)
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
        HBox assignedHeader = screenHeader("My jobs", jobs.length + " jobs");
        assignedHeader.getChildren().add(reportSpacer());
        if (hub.hasLatestReport(user.getUserId())) {
            Button viewBtn = action("View latest report", ev -> viewLatestReport());
            viewBtn.getStyleClass().add("button-soft");
            assignedHeader.getChildren().add(viewBtn);
        }
        Button reportBtn = action("Generate report", ev -> generateReportPopup());
        reportBtn.getStyleClass().add("button-soft");
        assignedHeader.getChildren().add(reportBtn);
        content.getChildren().add(assignedHeader);
        if (jobs.length == 0) {
            content.getChildren().add(emptyState("No jobs yet",
                    "Browse open errands to pick one up, or check the AI recommendations."));
            return;
        }

        // tab bar: one page per stage; the first non-empty stage opens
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
            tabs.getChildren().add(tab);
        }
        content.getChildren().add(tabs);

        renderStatusPage(buckets[first], counts[first], hints[first]);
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
            content.getChildren().add(jobRow(page[i]));
        }
    }

    /**
     * Travel-mode picker (Walking / Cycling / Driving): one shared control
     * on the Recommended and Plan my day screens. Selecting a mode stores
     * it in the facade and re-runs whatever screen is showing.
     */
    private javafx.scene.control.MenuButton modePicker(String currentMode,
                                                       Runnable onModeChange) {
        javafx.scene.control.MenuButton picker =
                Picker.stringPicker(currentMode, hub.getTravelModes(), choice -> {
                    try {
                        hub.setTravelMode(choice);
                    } catch (com.strawberryespresso.exception.InvalidInputException ex) {
                        // modes come from the facade itself; not reachable
                    }
                    if (onModeChange != null) onModeChange.run();
                });
        picker.getStyleClass().add("button-quiet");
        picker.setAccessibleText("Choose how you travel around campus");
        return picker;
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
        content.getChildren().add(screenHeader("Plan my day", "AI route order"));
        Label working = new Label("Detecting your location and planning your route...");
        working.getStyleClass().add("label-muted");
        content.getChildren().add(working);

        final long planToken = ++screenToken; // stale-render guard
        String runnerId = user.getUserId();
        runningTask = new Task<>() {
            @Override
            protected Void call() {
                final PlannerSchedule plan = hub.planMyRunJobs(runnerId);
                javafx.application.Platform.runLater(() -> {
                    if (planToken == screenToken) { // user still on this screen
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

    /** Renders the cross-checked route on the UI thread as instruction steps + action sections. */
    private void renderPlan(PlannerSchedule plan) {
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Plan my day",
                plan.getErrandCount() + " jobs · " + plan.getActionCount() + " actions · ~"
                        + PlannerSchedule.durationText(totalPlanMinutes(plan))));
        if (plan.getErrandCount() == 0) {
            content.getChildren().add(emptyState("No active jobs to plan",
                    "Accept an errand first - browse open errands to pick one up."));
            return;
        }

        // where the plan starts from + travel mode + how the order was produced
        HBox settings = new HBox(8);
        settings.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label origin = new Label("Starting from " + plan.getOrigin()
                + (plan.getOriginNote().isEmpty() ? "" : " - " + plan.getOriginNote()));
        origin.setWrapText(true);
        origin.getStyleClass().add("label-muted");
        HBox.setHgrow(origin, javafx.scene.layout.Priority.ALWAYS);
        settings.getChildren().addAll(origin, modePicker(hub.getTravelMode(), this::runPlanner));
        content.getChildren().add(settings);

        if (!plan.isAiUsed()) {
            content.getChildren().add(muted("AI offline - ordered by deadline (deterministic fallback)."));
        }

        // the numbered instruction list (AI-worded when online, deterministic otherwise)
        String[] instructions = plan.getInstructions();
        for (int s = 0; s < instructions.length; s++) {
            content.getChildren().add(planStep(s + 1, instructions[s]));
        }

        // errand cards grouped into action sections, with leg lines between
        Errand[] myJobs = hub.myAssignedErrands(user.getUserId());
        int[] assignment = plan.getActionAssignment();
        for (int i = 0; i < plan.getErrandCount(); i++) {
            if (i == 0 || assignment[i] != assignment[i - 1]) {
                content.getChildren().add(actionHeader(plan, i, assignment[i]));
            }
            content.getChildren().add(planRow(plan, i, myJobs));
            if (i + 1 < plan.getErrandCount() && assignment[i + 1] != assignment[i]) {
                content.getChildren().add(legLine(plan, i));
            }
        }
        if (plan.getConflictCount() == 0) {
            Label ok = new Label("No deadline conflicts detected.");
            ok.getStyleClass().add("label-status");
            content.getChildren().add(ok);
        }
    }

    /** Sum of every errand's travel + task time (the "~total" chip). */
    private double totalPlanMinutes(PlannerSchedule plan) {
        double total = 0;
        for (int i = 0; i < plan.getErrandCount(); i++) {
            total += plan.getEstimatedMinutes()[i];
        }
        return total;
    }

    /** One numbered instruction step: number circle + text. */
    private HBox planStep(int number, String text) {
        HBox step = new HBox(8);
        step.getStyleClass().add("plan-step");
        Label num = new Label(String.valueOf(number));
        num.getStyleClass().add("plan-step-number");
        Label body = new Label(text);
        body.getStyleClass().add("plan-step-text");
        body.setWrapText(true);
        body.setMaxWidth(512);
        HBox.setHgrow(body, javafx.scene.layout.Priority.ALWAYS);
        step.getChildren().addAll(num, body);
        step.setAccessibleText("Step " + number + ": " + text);
        return step;
    }

    /** Section header for one action: "Action 1 — KK5" + chip + finish time. */
    private HBox actionHeader(PlannerSchedule plan, int firstRow, int action) {
        Errand first = findById(hub.myAssignedErrands(user.getUserId()),
                plan.getOrderedErrandIds()[firstRow]);

        // count + total time of the errands in this action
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

        HBox head = new HBox(8);
        head.getStyleClass().add("plan-action-header");
        head.setAlignment(javafx.geometry.Pos.BASELINE_LEFT);
        String stop = first == null ? "stop" : first.getPickupLocation();
        Label title = new Label("Action " + (action + 1) + " — " + stop);
        title.getStyleClass().add("label-rowhead");
        Label chip = new Label(count + (count == 1 ? " errand · " : " errands · ")
                + "~" + PlannerSchedule.durationText(minutes));
        chip.getStyleClass().add("label-count");
        Label done = new Label("done by ~" + PlannerSchedule.clockText(finish));
        done.getStyleClass().add("label-muted");
        head.getChildren().addAll(title, chip, done);
        return head;
    }

    /** Travel leg between two actions: arrow + muted "4 min cycle to Main Library". */
    private HBox legLine(PlannerSchedule plan, int fromRow) {
        HBox leg = new HBox(8);
        leg.getStyleClass().add("plan-leg");
        leg.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Region arrow = new Region();
        arrow.getStyleClass().add("route-arrow");
        Errand next = findById(hub.myAssignedErrands(user.getUserId()),
                plan.getOrderedErrandIds()[fromRow + 1]);
        String legText = "~" + PlannerSchedule.durationText(plan.getTravelLegMinutes()[fromRow + 1])
                + " " + hub.getTravelMode().toLowerCase() + " to "
                + (next == null ? "next pickup" : next.getPickupLocation());
        Label text = new Label(legText);
        text.getStyleClass().add("label-muted");
        leg.getChildren().addAll(arrow, text);
        return leg;
    }

    /** Background failure (never leave the "Planning..." line up forever). */
    private void renderPlanError(Throwable t) {
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Plan my day", "error"));
        content.getChildren().add(muted(t == null
                ? "Planning failed." : "Planning failed: " + t.getMessage()));
    }

    /**
     * One planned job as a card: rank + id + estimate head, description,
     * route/deadline meta, and the conflict warning INSIDE the affected
     * card (conflictFlags is parallel to the order, so it lands on the
     * right row).
     */
    private VBox planRow(PlannerSchedule plan, int i, Errand[] myJobs) {
        String errandId = plan.getOrderedErrandIds()[i];
        Errand e = findById(myJobs, errandId);
        VBox row = new VBox(8);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        Label rank = new Label("#" + (i + 1) + " " + errandId);
        rank.getStyleClass().add("label-rowhead");
        Region gap = new Region();
        HBox.setHgrow(gap, javafx.scene.layout.Priority.ALWAYS);
        Label estimate = new Label("~" + PlannerSchedule.durationText(plan.getEstimatedMinutes()[i]));
        estimate.getStyleClass().add("label-price");

        if (e != null) {
            Label chip = new Label(e.getCategory());
            chip.getStyleClass().add("chip-category");
            head.getChildren().addAll(rank, chip, urgentBadge(e), gap, estimate);
        } else {
            head.getChildren().addAll(rank, gap, estimate);
        }

        row.getChildren().add(head);

        if (e != null) {
            Label desc = new Label(e.getCategory() + " - " + e.getDescription());
            desc.getStyleClass().add("errand-desc");
            desc.setWrapText(true);
            desc.setMaxWidth(512);
            row.getChildren().add(desc);

            HBox meta = new HBox(16);
            meta.getChildren().add(routeItem(e.getPickupLocation(), e.getDropoffLocation()));
            meta.getChildren().add(metaItem(e.getDeadline(), "meta-dot-peach"));
            row.getChildren().add(meta);
        }

        String conflict = plan.getConflictFlags()[i];
        if (conflict != null) {
            Label warn = new Label("[!] " + conflict);
            warn.getStyleClass().add("label-danger");
            warn.setWrapText(true);
            warn.setMaxWidth(512);
            row.getChildren().add(warn);
        }

        row.setAccessibleText("Job " + (i + 1) + " of " + plan.getErrandCount()
                + ": " + errandId + ", about "
                + PlannerSchedule.durationText(plan.getEstimatedMinutes()[i])
                + (conflict == null ? "" : ", conflict: " + conflict)
                + (e == null ? "" : ", deadline " + e.getDeadline()));
        return row;
    }

    /** Looks up an errand by id within one of the runner's own lists. */
    private Errand findById(Errand[] list, String errandId) {
        if (list == null) return null;
        for (int i = 0; i < list.length; i++) {
            if (list[i].getErrandId().equals(errandId)) return list[i];
        }
        return null;
    }

    /**
     * "Recommended errands": ranks the open errands for this runner by the
     * deterministic Smart Matching score from the runner's DETECTED
     * current location (AI rewrites the explanations). Runs in a
     * background Task because the location + AI HTTP calls can take
     * seconds.
     */
    private void runRecommendations() {
        runRecommendations(null);
    }

    /** Same screen, but ranked from a landmark the runner picked manually. */
    private void runRecommendations(String originOverride) {
        if (runningTask != null && runningTask.isRunning()) {
            return;
        }
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Recommended errands", "AI smart matching"));
        Label working = new Label(originOverride == null
                ? "Detecting your location, then ranking errands..."
                : "Ranking errands from " + originOverride + "...");
        working.getStyleClass().add("label-muted");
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

    /**
     * Renders the ranked errand cards plus the location row on the UI
     * thread. errorMessage is non-null when the ranking itself failed;
     * otherwise the row shows where the ranking started from (detected
     * or manually chosen) with a picker to re-rank from another spot.
     */
    private void renderRecommendations(MatchResult[] ranked, String errorMessage) {
        content.getChildren().clear();
        content.getChildren().add(screenHeader("Recommended errands",
                "top " + ranked.length + " matched for you"));
        content.getChildren().add(locationRow(errorMessage));

        if (errorMessage != null) {
            Label error = new Label(errorMessage);
            error.getStyleClass().add("label-error");
            error.setWrapText(true);
            content.getChildren().add(error);
            return;
        }
        if (ranked.length == 0) {
            content.getChildren().add(emptyState("No recommendations right now",
                    "No open errands match at the moment. "
                    + "Browse open errands to see everything."));
            return;
        }
        for (int i = 0; i < ranked.length; i++) {
            content.getChildren().add(recommendRow(ranked[i], i + 1));
        }
    }

    /**
     * Location row: "Ranked from X" + the detection note (or an error),
     * with a second row below holding the override landmark picker and
     * the travel-mode picker (HL: controls on their own row).
     */
    private VBox locationRow(String errorMessage) {
        HBox row = new HBox(8);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        String origin = hub.getLastOrigin();
        String note = hub.getLastOriginNote();
        Label from = new Label("Ranked from " + (origin.isEmpty() ? "-" : origin)
                + " by " + hub.getTravelMode().toLowerCase());
        from.getStyleClass().add("label-rowhead");
        Label noteLabel = new Label(errorMessage != null
                ? errorMessage
                : (note.isEmpty() ? "" : note));
        noteLabel.getStyleClass().add("label-muted");
        noteLabel.setWrapText(true);
        row.getChildren().addAll(from, noteLabel);

        VBox box = new VBox(8);
        box.getChildren().add(row);

        if (errorMessage == null) {
            HBox controls = new HBox(8);
            controls.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            javafx.scene.control.MenuButton picker =
                    Picker.landmarkPickerWithClear("Detected automatically",
                            choice -> runRecommendations(choice));
            picker.getStyleClass().add("button-quiet");
            picker.setAccessibleText("Rank errands from a different campus location");
            javafx.scene.control.MenuButton modes =
                    modePicker(hub.getTravelMode(), () -> runRecommendations(null));
            controls.getChildren().addAll(picker, modes);
            box.getChildren().add(controls);
        }
        return box;
    }

    /** One recommended errand as a card: rank + score head, explanation, Accept. */
    private VBox recommendRow(MatchResult m, int rank) {
        Errand e = m.getErrand();
        VBox row = new VBox(8);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        Label rankLabel = new Label("#" + rank + " " + e.getErrandId());
        rankLabel.getStyleClass().add("label-rowhead");
        Label chip = new Label(e.getCategory());
        chip.getStyleClass().add("chip-category");
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(rankLabel, chip, urgentBadge(e), spacer, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(736);

        // score leads the reasoning line (HL): "85/100 — verdict. facts"
        Label why = new Label(m.getExplanation());
        why.setWrapText(true);
        why.setMaxWidth(736);
        why.getStyleClass().add("label-muted");

        row.getChildren().addAll(head, desc, metaRow(e), why);

        HBox buttons = new HBox(8);
        buttons.setAlignment(javafx.geometry.Pos.BOTTOM_RIGHT);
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
        buttons.getChildren().add(accept);
        row.getChildren().add(buttons);
        return row;
    }

    /** Browse with smart search: keyword, price range, pickup, urgent-only filters. */
    private static final int BROWSE_PAGE_SIZE = 10;
    private Errand[] browseResults = new Errand[0];
    private int browsePage = 1;

    private void showBrowse() {
        content.getChildren().clear();
        browsePage = 1;
        Errand[] all = searchErrands("", "", "", null, false);
        content.getChildren().add(screenHeader("Browse open errands", all.length + " open"));

        TextField keyword = new TextField();
        keyword.setPromptText("e.g. parcel, lunch");
        keyword.getStyleClass().add("field");
        keyword.setMaxWidth(264);
        TextField minPay = new TextField();
        minPay.setPromptText("Min RM");
        minPay.getStyleClass().add("field");
        minPay.setMaxWidth(96);
        TextField maxPay = new TextField();
        maxPay.setPromptText("Max RM");
        maxPay.getStyleClass().add("field");
        maxPay.setMaxWidth(96);
        for (TextField payField : new TextField[]{minPay, maxPay}) {
            payField.setTextFormatter(new javafx.scene.control.TextFormatter<>(change -> {
                String newText = change.getControlNewText();
                if (newText.matches("\\d{0,3}(\\.\\d{0,2})?")) {
                    return change;
                }
                return null;
            }));
        }

        final String[] pickupValue = {null};
        javafx.scene.control.MenuButton pickup = Picker.landmarkPickerWithClear("Any location",
                value -> pickupValue[0] = value);
        pickup.getStyleClass().add("field");
        pickup.setMaxWidth(200);
        javafx.scene.control.CheckBox urgentOnly = new javafx.scene.control.CheckBox("Urgent only");

        Button search = new Button("Search");
        search.setOnAction(ev -> renderBrowseResults(searchErrands(keyword.getText(),
                minPay.getText(), maxPay.getText(), pickupValue[0], urgentOnly.isSelected())));

        // one shared control height so the checkbox and buttons sit on the
        // same centre line as the 30px fields instead of the row's top
        urgentOnly.setMaxHeight(30);
        search.setMinHeight(30);

        HBox filters = new HBox(8);
        filters.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        filters.getChildren().addAll(keyword, minPay, maxPay, pickup, urgentOnly, search);
        content.getChildren().add(filters);

        // unfiltered initial view (own errands excluded)
        renderBrowseResults(all);
    }

    /** Runs the facade search with the typed filters (blank = no filter). */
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

    /** Renders the current page of the (filtered) results, plus the pager. */
    private void renderBrowseResults(Errand[] results) {
        // remove previous result cards, keep title + filter bar
        content.getChildren().removeIf(node -> "browse-result".equals(node.getId()));
        browseResults = results;
        browsePage = 1;
        if (results.length == 0) {
            Label none = muted("Nothing matches those filters. Clear them and search again.");
            none.setId("browse-result");
            content.getChildren().add(none);
            return;
        }
        renderBrowsePage();
    }

    /** Draws one page of up to BROWSE_PAGE_SIZE rows + the "< 2 of 4 >" pager. */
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

    /** "<  page X of Y  >" pager, bottom-right. */
    private HBox buildPager(int totalPages) {
        Button prev = new Button("<");
        prev.getStyleClass().add("pager-button");
        prev.setDisable(browsePage <= 1);
        Button next = new Button(">");
        next.getStyleClass().add("pager-button");
        next.setDisable(browsePage >= totalPages);
        Label pageLabel = new Label(browsePage + " of " + totalPages);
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

        HBox pager = new HBox(12);
        pager.setId("browse-result");
        pager.getStyleClass().add("pager");
        pager.getChildren().addAll(prev, pageLabel, next);
        return pager;
    }
    // ---- weekly performance report (top-right of My jobs) ----

    /** Stretchy spacer pushing the Generate report button to the right. */
    private Region reportSpacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        return spacer;
    }

    /**
     * Generates the week's report in a background Task (AI call can take
     * seconds) and shows the result in a popup: scorecard, earnings-by-
     * category bar chart, AI narrative + tips, week-over-week deltas and
     * a link to open the saved HTML report. Same-week generation refreshes
     * the existing report; a new calendar week creates a new one.
     */
    private void generateReportPopup() {
        if (runningTask != null && runningTask.isRunning()) {
            return; // one AI call at a time (same guard as the planner)
        }

        javafx.scene.control.Dialog<Void> waitDialog = new javafx.scene.control.Dialog<>();
        waitDialog.setTitle("Weekly report");
        if (getWindow() != null) {
            waitDialog.initOwner(getWindow());
        }
        VBox waiting = new VBox(8);
        waiting.getStyleClass().add("login-card");
        Label working = new Label("Generating your weekly report...");
        working.getStyleClass().add("label-muted");
        waiting.getChildren().add(working);
        waitDialog.getDialogPane().setContent(waiting);
        waitDialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        javafx.scene.control.ButtonType cancelType = javafx.scene.control.ButtonType.CANCEL;
        waitDialog.getDialogPane().getButtonTypes().add(cancelType);
        // result() becomes null when closed; the Task still finishes and
        // simply does not open a second dialog
        final boolean[] cancelled = {false};
        final WeeklyReport[] result = new WeeklyReport[1]; // report when done
        waitDialog.setOnCloseRequest(ev -> cancelled[0] = true);
        final javafx.scene.control.Dialog<Void> waitRef = waitDialog;
        final String runnerId = user.getUserId();

        runningTask = new Task<Void>() {
            @Override
            protected Void call() {
                try {
                    result[0] = hub.generateWeeklyReport(runnerId);
                } catch (Exception ex) {
                    // Task.setOnFailed below shows the message on the FX thread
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
        // blocks until the Task closes the wait dialog (or the user cancels);
        // opening the report popup from HERE (not from inside runLater) keeps
        // it out of nested event processing, which rendered blank before
        waitDialog.showAndWait();
        if (!cancelled[0] && result[0] != null) {
            if (result[0].isUnchanged()) {
                showNoChangesNotice();
            } else {
                // generation done: open the saved HTML twin straight away
                openReportInBrowser(result[0]);
            }
            showAssigned(); // refresh so the "View latest report" button appears
        }
    }

    /** Small notice when generation found no data changes and was stopped. */
    private void showNoChangesNotice() {
        javafx.scene.control.Dialog<Void> notice = new javafx.scene.control.Dialog<>();
        notice.setTitle("Weekly report");
        notice.setHeaderText("No changes detected. Generation stopped");
        VBox body = new VBox(8);
        body.getStyleClass().add("login-card");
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
        // Keep the notice open until the user dismisses it explicitly.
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
        notice.showAndWait(); // modal: blocks here until the user closes it
    }

    /**
     * Opens the runner's stored latest report directly in the browser
     * (no AI call, no regeneration) - for when they just want to look
     * at it again.
     */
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

    /** Opens the saved HTML report in the default browser (guarded). */
    private void openReportInBrowser(WeeklyReport r) {
        String path = com.strawberryespresso.fileio.TextFileUtil.resolve(
                "reports/report_" + r.getRunnerId() + "_" + r.getWeekStart() + ".html");
        try {
            java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
            if (java.awt.Desktop.isDesktopSupported()
                    && desktop.isSupported(java.awt.Desktop.Action.BROWSE)) {
                desktop.browse(java.nio.file.Paths.get(path).toUri());
                return;
            }
        } catch (Exception ignored) {
            // fall through to the path message below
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

    private void showProfile(){        content.getChildren().clear();
        double rating = hub.getRunnerAverageRating(user.getUserId());
        RunnerProfileView profileView = new RunnerProfileView(
                user.getUserId(),
                user.getName(),
                rating,
                user.getPhotoPath()
        );

        profileView.setOnSaveProfile((newName, newPhotoPath) -> {
            hub.updateProfile(user.getUserId(), newName, newPhotoPath);
            roleLabel.setText(newName + " _ Runner");
        });

        // plain-array build (course rule: no JavaFX collections for object
        // storage): count pass then fill pass over the assigned errands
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

    /** One of the runner's jobs as a card: id, badge, price, meta dots, action. */
    private VBox jobRow(Errand e) {
        VBox row = new VBox(8);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        Label id = new Label(e.getErrandId());
        id.getStyleClass().add("label-rowhead");
        Label chip = new Label(e.getCategory());
        chip.getStyleClass().add("chip-category");
        Label badge = statusBadge(e.getStatus());
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, chip, badge, urgentBadge(e), spacer, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(736);

        row.getChildren().addAll(head, desc, metaRow(e));

        // status message on its own row; every button sits together in one
        // bottom-left row so they align across cards
        Label message = null;
        Button primary = null;
        Button seeRating = null;
        String s = e.getStatus();
        if (Errand.STATUS_ACCEPTED.equals(s)) {
            primary = action("Mark completed", ev -> {
                try {
                    hub.completeErrand(user.getUserId(), e.getErrandId());
                    showAssigned();
                } catch (ErrandNotFoundException | BusinessRuleException ex) {
                    DialogUtil.showBusinessRule((BusinessRuleException) ex);
                }
            });
        } else if (Errand.STATUS_COMPLETED.equals(s)) {
            // show the payment state and any rating the requester left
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
                seeRating = action("See rating", ev -> showRatingDialog(e));
            }
        }
        if (message != null) {
            row.getChildren().add(message);
        }
        HBox actions = new HBox(8);
        actions.setAlignment(javafx.geometry.Pos.BOTTOM_RIGHT);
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

    /** Opens the errand chat with the requester. */
    private Button chatButton(Errand e) {
        Button chat = new Button("Chat");
        chat.getStyleClass().add("button-soft");
        chat.setOnAction(ev -> new ChatDialog(hub, user, e, getWindow()).show());
        return chat;
    }

    /** Shows the requester's rating (stars + comment) for one of the runner's jobs. */
    private void showRatingDialog(Errand e) {
        Rating r = hub.ratingFor(e.getErrandId());
        if (r == null) {
            return;
        }

        VBox box = new VBox(8);
        box.getStyleClass().add("login-card");
        Label heading = new Label("Rating for " + e.getErrandId());
        heading.getStyleClass().add("label-section");
        Label from = new Label("From " + e.getRequesterId());
        from.getStyleClass().add("label-muted");

        // stars + numeric value, same look as the profile page
        HBox ratingLine = new HBox(8);
        ratingLine.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        ratingLine.getChildren().addAll(StarRating.displayFor(r.getStars(), 18),
                muted(r.getStars() + ".0 stars"));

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
        dialog.getDialogPane().getButtonTypes().add(
                javafx.scene.control.ButtonType.CLOSE);
        dialog.showAndWait();
    }

    /** Browse card with Accept; urgent errands carry a badge. */
    private VBox browseRow(Errand e) {
        VBox row = new VBox(8);
        row.getStyleClass().add("card");

        HBox head = new HBox(8);
        Label id = new Label(e.getErrandId());
        id.getStyleClass().add("label-rowhead");
        Label chip = new Label(e.getCategory());
        chip.getStyleClass().add("chip-category");
        Label badge = statusBadge(e.getStatus());
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        Label pay = new Label("RM " + String.format("%.2f", e.getPayment()));
        pay.getStyleClass().add("label-price");
        head.getChildren().addAll(id, chip, badge, urgentBadge(e), spacer, pay);

        Label desc = new Label(e.getCategory() + " - " + e.getDescription());
        desc.getStyleClass().add("errand-desc");
        desc.setWrapText(true);
        desc.setMaxWidth(736);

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

        HBox buttons = new HBox(8);
        buttons.setAlignment(javafx.geometry.Pos.BOTTOM_RIGHT);
        buttons.getChildren().addAll(accept);
        row.getChildren().add(buttons);
        return row;
    }

    /** "URGENT" badge for requester-flagged errands (worded, never colour alone).
     *  Non-urgent and Completed errands get an empty label, never null:
     *  JavaFX refuses null children and would crash the whole dashboard
     *  build. Completed errands no longer need the urgency flag on screen. */
    private Label urgentBadge(Errand e) {
        if (!e.isUrgent() || Errand.STATUS_COMPLETED.equals(e.getStatus())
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

    /** Route / deadline / requester meta items in one row; the route uses a
     *  small teal arrow between pickup and drop-off. */
    private HBox metaRow(Errand e) {
        HBox meta = new HBox(16);
        meta.getChildren().add(routeItem(e.getPickupLocation(), e.getDropoffLocation()));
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

    private Button action(String text, javafx.event.EventHandler<javafx.event.ActionEvent> handler) {
        Button b = new Button(text);
        b.setOnAction(handler);
        return b;
    }

    /** Main window for dialog ownership, resolved from the live scene. */
    private javafx.stage.Window getWindow() {
        return root.getScene() == null ? null : root.getScene().getWindow();
    }

    /** Screen title with a summary chip beside it (e.g. "3 open errands"). */
    private HBox screenHeader(String text, String countText) {
        HBox header = new HBox(8);
        header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label titleLabel = new Label(text);
        titleLabel.getStyleClass().add("label-section");
        Label count = new Label(countText);
        count.getStyleClass().add("label-count");
        header.getChildren().addAll(titleLabel, count);
        return header;
    }

    /** Worded empty state: hint card guiding to the next action. */
    private VBox emptyState(String titleText, String hint) {
        VBox box = new VBox(4);
        box.getStyleClass().add("empty-state");
        Label head = new Label(titleText);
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
