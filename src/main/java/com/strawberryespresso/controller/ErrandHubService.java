package com.strawberryespresso.controller;

import com.strawberryespresso.ai.AIHelper;
import com.strawberryespresso.ai.AIServiceException;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.MatchResult;
import com.strawberryespresso.model.Message;
import com.strawberryespresso.model.Payment;
import com.strawberryespresso.model.PlannerSchedule;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.User;
import com.strawberryespresso.model.WeeklyReport;

/**
 * Facade over the controllers implementing the 10-step errand workflow with
 * enforced business rules. The console menu and GUI both call ONLY this
 * class, keeping them thin clients of the Java backend.
 *
 * Workflow: create -> planner (AI, cross-checked) -> match (deterministic
 * score + AI explanation) -> accept -> requester confirm -> runner start ->
 * runner complete -> payment -> rating.
 */
public class ErrandHubService {

    private final UserController users;
    private final ErrandController errands;
    private final RatingController ratings;
    private final PaymentController payments;
    private final MessageController messages;
    private final SavedController saved;
    private final ReportStoreController reportStore;
    private final ReportService reports;
    private final MatchingService matching;
    private final AIHelper ai;           // null when AI is unavailable (fallback mode)
    private final PlannerService planner;
    private final LocationService location;   // runner current-location detection
    private final RouteService routes;        // measured travel times + travel modes
    private String lastOrigin = "";          // origin of the last recommendation
    private String lastOriginNote = "";       // detection note for the last recommendation
    private String travelMode = RouteService.MODE_WALK; // ranking/planning travel mode

    public ErrandHubService() {
        com.strawberryespresso.cloud.CloudSync.configure();
        users = new UserController();
        errands = new ErrandController();
        ratings = new RatingController();
        payments = new PaymentController();
        messages = new MessageController();
        saved = new SavedController();
        reportStore = new ReportStoreController();
        pullCloudMerges();
        bootstrapCloudPush();
        routes = new RouteService();
        matching = new MatchingService(errands, ratings, routes);

        AIHelper helper = null;
        try {
            helper = new AIHelper();
        } catch (AIServiceException e) {
            System.out.println("[AI] " + e.getMessage());
        }
        ai = helper;
        planner = ai == null ? null : new PlannerService(ai, errands, routes);
        reports = new ReportService(ai, errands, payments, ratings, users,
                new ReportService.ReportStore() {
                    public String[] loadLatestRecord(String runnerId) {
                        return reportStore.loadLatestRecord(runnerId);
                    }
                    public void saveReport(String runnerId, String weekStart,
                                           String signature, String[] txtLines, long stamp) {
                        reportStore.saveReport(runnerId, weekStart, signature, txtLines, stamp);
                    }
                });
        location = new LocationService();
    }

    /** True when the AI service is configured; false = fallback mode. */
    public boolean isAiAvailable() {
        return ai != null;
    }

    /** True when cloud sync is configured in config.txt (FIREBASE_DB_URL). */
    public boolean isCloudAvailable() {
        return com.strawberryespresso.cloud.CloudSync.isConfigured();
    }

    /** Human-readable cloud status for the startup line and login screen. */
    public String cloudStatus() {
        return com.strawberryespresso.cloud.CloudSync.statusText();
    }

    /**
     * Startup cloud merge (last-write-wins): pulls every store and applies
     * only cloud records whose updatedAt stamp is strictly newer than the
     * local record's stamp (persisted in data/sync_state.txt across runs).
     * The merged stores are then rewritten to the local txt files.
     * Note: saved/bookmarks, availability and baseLocation are retired
     * features and are NOT synced.
     */
    private void pullCloudMerges() {
        mergeStore("users");
        mergeStore("errands");
        mergeStore("ratings");
        mergeStore("payments");
        mergeStore("messages");
        mergeStore("reports");
    }

    private void mergeStore(String store) {
        com.strawberryespresso.cloud.CloudSync.Records cloud =
                com.strawberryespresso.cloud.CloudSync.pull(store);
        if (cloud == null) return; // offline or empty store: stay local

        boolean applied = false;
        for (int i = 0; i < cloud.ids.length; i++) {
            long local = com.strawberryespresso.cloud.CloudSync.stampOf(store, cloud.ids[i]);
            if (local == -1) continue; // deleted here; cloud copy stale (will match on DELETE)
            if (cloud.updated[i] <= local) continue; // local copy is current or newer
            if ("users".equals(store)) {
                String avatar = com.strawberryespresso.cloud.CloudSync.avatarOf(cloud.raw[i]);
                users.applyCloudRecord(cloud.ids[i], cloud.fields[i], avatar);
            } else if ("errands".equals(store)) {
                errands.applyCloudRecord(cloud.ids[i], cloud.fields[i]);
            } else if ("ratings".equals(store)) {
                ratings.applyCloudRecord(cloud.ids[i], cloud.fields[i]);
            } else if ("payments".equals(store)) {
                payments.applyCloudRecord(cloud.ids[i], cloud.fields[i]);
            } else if ("messages".equals(store)) {
                messages.applyCloudRecord(cloud.ids[i], cloud.fields[i]);
            } else if ("reports".equals(store)) {
                reportStore.applyCloudRecord(cloud.ids[i], cloud.fields[i]);
            }
            com.strawberryespresso.cloud.CloudSync.setStamp(store, cloud.ids[i], cloud.updated[i]);
            applied = true;
        }
        if (applied) rewriteStoreFile(store);
    }

    /** Rewrites the local txt of one store after a merge (full save). */
    private void rewriteStoreFile(String store) {
        if ("users".equals(store)) users.saveMerged();
        else if ("errands".equals(store)) errands.saveMerged();
        else if ("ratings".equals(store)) ratings.saveMerged();
        else if ("payments".equals(store)) payments.saveMerged();
        else if ("messages".equals(store)) messages.saveMerged();
        else if ("reports".equals(store)) reportStore.saveMerged();
    }

    /**
     * One-time per run: syncs every store so a fresh cloud database is
     * bootstrapped with the machine's full local data (pushAll pushes
     * records the cloud has never seen, even unchanged ones) while an
     * up-to-date cloud stays untouched. User push needs an explicit call
     * because users.save() normally only runs on register/role/profile
     * changes; the other controllers save on every mutation anyway.
     */
    private void bootstrapCloudPush() {
        if (!com.strawberryespresso.cloud.CloudSync.isConfigured()) return;
        users.syncAll();
        errands.syncAll();
        ratings.syncAll();
        payments.syncAll();
        messages.syncAll();
        reportStore.syncAll();
    }

    // ---- step 0: account management ----

    /**
     * Registers a new account. No location is stored: the runner's current
     * position is detected at recommendation time instead (see
     * recommendErrands), so a fixed registration location is not needed.
     */
    public User register(String userId, String name, String password, boolean asRunner)
            throws InvalidInputException {
        Validator.requireUserId(userId);
        Validator.requireText(name, "Name");
        Validator.requireText(password, "Password");
        if (password.length() < 6) {
            throw new InvalidInputException("Password must be at least 6 characters.");
        }
        if (!users.register(userId, name, password, asRunner)) {
            throw new InvalidInputException("User ID '" + userId + "' is already taken.");
        }
        return users.findById(userId);
    }

    /**
     * Compatibility overload for the older registration forms that still
     * ask for a base location; the location argument is accepted and
     * IGNORED (location now comes from detection, not registration).
     */
    public User register(String userId, String name, String password,
                         boolean asRunner, String baseLocation) throws InvalidInputException {
        return register(userId, name, password, asRunner);
    }

    public User login(String userId, String password) {
        return users.login(userId, password);
    }

    public User switchRole(String userId) throws BusinessRuleException {
        if (users.findById(userId) == null) {
            throw new BusinessRuleException("User not found: " + userId);
        }
        users.switchRole(userId);
        return users.findById(userId);
    }

    public boolean updateProfile(String userId, String newName, String newPhotoPath) {
        return users.updateProfile(userId, newName, newPhotoPath);
    }

    /** Public user lookup for display (e.g. the runner profile on a card). */
    public User getUserById(String userId) {
        return users.findById(userId);
    }

    // ---- steps 1-2: create errand, then AI planner ----

    /**
     * Runner-side planner ("Plan my day"): organises the runner's ACCEPTED
     * jobs into a sensible route starting from the runner's DETECTED
     * current location (IP geolocation; UM Central fallback - the origin +
     * note are on the schedule), using the currently selected travel mode.
     * AI suggests the order; the backend cross-checks deadlines and travel
     * times deterministically. Returns a usable schedule even when AI is
     * offline (deadline-first order, flagged via isAiUsed()).
     */
    public PlannerSchedule planMyRunJobs(String runnerId) {
        Errand[] mine = errands.findByRunner(runnerId);
        // only active jobs count: Accepted (a Pending/Cancelled line here
        // would mean the runnerId column is stale, but filter defensively)
        int n = 0;
        for (int i = 0; i < mine.length; i++) {
            if (Errand.STATUS_ACCEPTED.equals(mine[i].getStatus())) n++;
        }
        Errand[] active = new Errand[n];
        int k = 0;
        for (int i = 0; i < mine.length; i++) {
            if (Errand.STATUS_ACCEPTED.equals(mine[i].getStatus())) active[k++] = mine[i];
        }

        LocationService.Detection d = location.detect();
        PlannerService service = planner != null
                ? planner : new PlannerService(null, errands, routes);
        return service.planRunJobs(active, d.landmark, d.note, travelMode);
    }

    public Errand createErrand(String requesterId, String category, String description,
                               String pickup, String dropoff, String deadline,
                               double payment) throws InvalidInputException, BusinessRuleException {
        return createErrand(requesterId, category, description, pickup, dropoff, deadline,
                payment, false);
    }

    public Errand createErrand(String requesterId, String category, String description,
                               String pickup, String dropoff, String deadline,
                               double payment, boolean urgent)
            throws InvalidInputException, BusinessRuleException {
        User requester = users.findById(requesterId);
        if (requester == null) throw new BusinessRuleException("Requester not found: " + requesterId);
        if (requester.isRunnerRoleActive()) {
            throw new BusinessRuleException(
                    "You are currently in Runner mode. Switch to Requester role to post errands.");
        }

        Validator.requireText(category, "Category");
        Validator.requireText(description, "Description");
        if (!CampusMap.isKnownLocation(pickup)) {
            throw new InvalidInputException(
                    "Pickup location must be one of: " + String.join(", ", CampusMap.getLandmarks()));
        }
        boolean onSite = Errand.DROP_OFF_SAME.equals(dropoff);
        if (!onSite && !CampusMap.isKnownLocation(dropoff)) {
            throw new InvalidInputException(
                    "Drop-off location must be one of: " + String.join(", ", CampusMap.getLandmarks())
                    + ", or 'Same as pickup' for errands done at one location.");
        }
        Validator.requireFutureDate(deadline, "Deadline");
        payment = Validator.requirePayment(String.valueOf(payment), "Payment");
        if (!onSite && pickup.equalsIgnoreCase(dropoff)) {
            throw new InvalidInputException("Pickup and drop-off cannot be the same location. "
                    + "Use 'Same as pickup' for on-site errands.");
        }

        return errands.create(requesterId, category, description, pickup, dropoff, deadline,
                payment, urgent);
    }

    // ---- steps 3-4: matching (deterministic scoring; AI adds explanation) ----

    /**
     * "Recommended errands": deterministic weighted scores rank the open
     * errands for one runner FROM THE RUNNER'S DETECTED CURRENT LOCATION
     * (IP geolocation snapped to the nearest campus landmark; UM Central
     * fallback), using the currently selected travel mode. When AI is
     * available, AIHelper rewrites each explanation in friendlier language
     * (score/rank are never AI's).
     */
    public MatchResult[] recommendErrands(String runnerId) throws BusinessRuleException {
        User runner = users.findById(runnerId);
        if (runner == null) throw new BusinessRuleException("Runner not found: " + runnerId);
        if (!runner.isRunnerRoleActive()) {
            throw new BusinessRuleException(
                    "You are currently in Requester mode. Switch to Runner role to get errand recommendations.");
        }
        LocationService.Detection d = location.detect();
        return recommendFromOrigin((com.strawberryespresso.model.Runner) runner, d.landmark, d.note);
    }

    /**
     * Same ranking, but from a landmark the runner picked manually
     * (overrides auto-detection; skips the network call entirely).
     */
    public MatchResult[] recommendErrands(String runnerId, String originOverride)
            throws BusinessRuleException, InvalidInputException {
        User runner = users.findById(runnerId);
        if (runner == null) throw new BusinessRuleException("Runner not found: " + runnerId);
        if (!runner.isRunnerRoleActive()) {
            throw new BusinessRuleException(
                    "You are currently in Requester mode. Switch to Runner role to get errand recommendations.");
        }
        if (!CampusMap.isKnownLocation(originOverride)) {
            throw new InvalidInputException(
                    "Location must be one of: " + String.join(", ", CampusMap.getLandmarks()));
        }
        return recommendFromOrigin((com.strawberryespresso.model.Runner) runner,
                originOverride, "Ranking from " + originOverride + " (chosen manually).");
    }

    private MatchResult[] recommendFromOrigin(com.strawberryespresso.model.Runner runner,
                                              String origin, String note) {
        lastOrigin = origin;
        lastOriginNote = note;
        MatchResult[] all = matching.rankErrands(runner, errands.findOpen(), origin, travelMode);
        // only the top 5 are shown (and sent to the AI rewrite) - keeps the
        // prompt short and the list focused
        int n = Math.min(5, all.length);
        MatchResult[] ranked = new MatchResult[n];
        for (int i = 0; i < n; i++) ranked[i] = all[i];
        if (ai != null && ranked.length > 0) {
            rewriteErrandExplanations(runner, ranked, origin);
        }
        return ranked;
    }

    /** Landmark the last recommendErrands() call was ranked from. */
    public String getLastOrigin() { return lastOrigin; }

    /** User-facing detection note from the last recommendErrands() call. */
    public String getLastOriginNote() { return lastOriginNote; }

    /** Travel mode used for the last recommendation / plan (Walking/Cycling/Driving). */
    public String getTravelMode() { return travelMode; }

    /** Travel modes the runner can choose between (for UI pickers). */
    public String[] getTravelModes() { return RouteService.getModes(); }

    /**
     * Sets the travel mode used by recommendations and the planner; takes
     * effect on the next call (the UI re-runs the ranking after switching).
     * Unknown values are rejected.
     */
    public void setTravelMode(String mode) throws InvalidInputException {
        if (!RouteService.isKnownMode(mode)) {
            throw new InvalidInputException(
                    "Travel mode must be one of: " + String.join(", ", RouteService.getModes()));
        }
        travelMode = RouteService.MODE_WALK.equalsIgnoreCase(mode) ? RouteService.MODE_WALK
                : RouteService.MODE_BIKE.equalsIgnoreCase(mode) ? RouteService.MODE_BIKE
                : RouteService.MODE_DRIVE;
    }

    /**
     * Asks the LLM for a very short verdict per ranked errand. The shown
     * line is: "<score>/100 — <verdict>. <facts>" (HL: score first,
     * reasoning short). The deterministic facts sentence is ALWAYS kept
     * verbatim; the AI adds wording only (scores/times never AI-decided).
     * AI failure is non-fatal: the facts line stands alone.
     */
    private void rewriteErrandExplanations(com.strawberryespresso.model.Runner runner,
                                           MatchResult[] ranked, String origin) {
        StringBuilder facts = new StringBuilder();
        for (int i = 0; i < ranked.length; i++) {
            facts.append(i + 1).append(". ").append(ranked[i].getErrand().getErrandId())
                 .append(" (match score ").append(ranked[i].getScore())
                 .append("/100): ").append(ranked[i].getExplanation()).append('\n');
        }
        String prompt = "A student runner (" + runner.getName() + ", currently at "
                + origin + ", travelling by " + travelMode.toLowerCase()
                + ") asked which campus errands to pick up.\n" + facts
                + "For each errand above, in the same order, reply with exactly one line: "
                + "ErrandId: verdict\n"
                + "where verdict is a VERY SHORT phrase (max 6 words) judging this errand "
                + "for the runner (e.g. \"great pick\", \"pays well\", \"far for the pay\"). "
                + "Do NOT restate the score, payment or times. Output nothing else.";

        try {
            String reply = ai.ask(prompt);
            for (int i = 0; i < ranked.length; i++) {
                // HL: the closest pickup IS the verdict — "near pickup" wins
                // over whatever the LLM said (e.g. "pays well"). MatchingService
                // marks the nearest errand with a [NEAREST] prefix (stripped here).
                String factLine = ranked[i].getExplanation();
                boolean nearest = factLine.startsWith("[NEAREST]");
                if (nearest) factLine = factLine.substring("[NEAREST]".length());
                String verdict = nearest ? "near pickup"
                        : extractReasonFor(reply, ranked[i].getErrand().getErrandId());
                if (verdict != null && !verdict.isEmpty()) {
                    String phrase = verdict.endsWith(".") || verdict.endsWith("!")
                            ? verdict : verdict + ".";
                    ranked[i].setExplanation(ranked[i].getScore() + "/100 — "
                            + phrase + " " + factLine);
                } else {
                    ranked[i].setExplanation(factLine);
                }
            }
        } catch (AIServiceException ex) {
            // AI wording is optional; keep the deterministic explanations
            // (strip markers so they never reach the UI)
            for (int i = 0; i < ranked.length; i++) {
                String factLine = ranked[i].getExplanation();
                if (factLine.startsWith("[NEAREST]")) {
                    ranked[i].setExplanation(factLine.substring("[NEAREST]".length()));
                }
            }
        }
    }

    /**
     * Tolerant extraction (String methods only): finds the subject's name
     * (errand id or runner name) in the reply and takes the text after the
     * following colon. Handles plain lines ("E001: great pick"), JSON
     * arrays of strings, and JSON objects ("E001": "great pick") — for a
     * JSON string value the quoted text is taken whole.
     */
    private String extractReasonFor(String reply, String subject) {
        int nameIdx = reply.indexOf(subject);
        if (nameIdx < 0) return null;
        int colon = reply.indexOf(':', nameIdx + subject.length());
        if (colon < 0) return null;
        int start = colon + 1;
        while (start < reply.length() && reply.charAt(start) == ' ') start++;
        // JSON string value: take the quoted text whole
        if (start < reply.length() && reply.charAt(start) == '"') {
            int close = reply.indexOf('"', start + 1);
            if (close < 0) return null;
            return reply.substring(start + 1, close).trim();
        }
        int end = start;
        while (end < reply.length()) {
            char c = reply.charAt(end);
            if (c == '"' || c == '\n') break;
            end++;
        }
        String reason = reply.substring(start, end).trim();
        // strip trailing JSON separators and quotes
        while (reason.length() > 0 && ",]\"".indexOf(reason.charAt(reason.length() - 1)) >= 0) {
            reason = reason.substring(0, reason.length() - 1).trim();
        }
        return reason;
    }

    // ---- step 5: runner accepts ----

    public void acceptErrand(String runnerId, String errandId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        User runner = users.findById(runnerId);
        if (runner == null) throw new BusinessRuleException("Runner not found: " + runnerId);
        if (!runner.isRunnerRoleActive()) {
            throw new BusinessRuleException(
                    "You are currently in Requester mode. Switch to Runner role to accept errands.");
        }
        if (e.getRequesterId().equals(runnerId)) {
            throw new BusinessRuleException("You cannot accept your own errand.");
        }
        if (!e.getStatus().equals(Errand.STATUS_PENDING)) {
            throw new BusinessRuleException(
                    "Errand " + errandId + " is no longer open (status: " + e.getStatus() + ").");
        }
        if (errands.countActiveByRunner(runnerId) >= 4) {
            throw new BusinessRuleException("Runner already has the maximum 4 active errands.");
        }
        if (!errands.assignRunner(errandId, runnerId)) {
            throw new BusinessRuleException("Could not assign runner; errand may be taken.");
        }
    }

    // ---- runner completes the accepted errand ----

    public void completeErrand(String runnerId, String errandId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        if (!e.getRunnerId().equals(runnerId)) {
            throw new BusinessRuleException("Only the assigned runner can complete this errand.");
        }
        if (!errands.completeErrand(errandId, runnerId)) {
            throw new BusinessRuleException(
                    "Errand " + errandId + " cannot be completed now (status: " + e.getStatus() + ").");
        }
        // chat is only usable while the errand is Accepted - clear the
        // thread (locally and in the cloud) once the work is done
        messages.deleteByErrand(errandId);
    }

    // ---- requester cancels the errand (before completion/payment) ----

    /**
     * The requester cancels an errand. Allowed while Pending or Accepted;
     * once Completed the work is done and payment becomes due, so a
     * completed errand can no longer be cancelled. Runners cannot cancel.
     */
    public void cancelErrand(String requesterId, String errandId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        if (!e.getRequesterId().equals(requesterId)) {
            throw new BusinessRuleException("Only the requester can cancel this errand.");
        }
        if (payments.findByErrand(errandId) != null) {
            throw new BusinessRuleException(
                    "This errand already has a payment recorded and can no longer be cancelled.");
        }
        if (!errands.cancelErrand(errandId, requesterId)) {
            throw new BusinessRuleException(
                    "Errand " + errandId + " cannot be cancelled now (status: " + e.getStatus() + ").");
        }
        // chat is only usable while the errand is Accepted - clear the
        // thread (locally and in the cloud) on cancellation too
        messages.deleteByErrand(errandId);
    }

    // ---- step 8: payment recorded (simulated) ----

    public Payment recordPayment(String requesterId, String errandId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        if (!e.getRequesterId().equals(requesterId)) {
            throw new BusinessRuleException("Only the requester can record the payment.");
        }
        if (!e.getStatus().equals(Errand.STATUS_COMPLETED)) {
            throw new BusinessRuleException("Payment can only be recorded after completion.");
        }
        if (payments.findByErrand(errandId) != null) {
            throw new BusinessRuleException("A payment is already recorded for this errand.");
        }
        return payments.record(errandId, requesterId, e.getRunnerId(), e.getPayment());
    }

    public Payment markPaid(String requesterId, String errandId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        if (!e.getRequesterId().equals(requesterId)) {
            throw new BusinessRuleException("Only the requester can mark the payment as paid.");
        }
        Payment p = payments.findByErrand(errandId);
        if (p == null) throw new BusinessRuleException("No payment recorded yet for this errand.");
        return payments.markPaid(errandId);
    }

    // ---- step 9: rating ----

    public Rating rateRunner(String requesterId, String errandId, int stars, String comment)
            throws ErrandNotFoundException, BusinessRuleException, InvalidInputException {
        Errand e = requireErrand(errandId);
        if (!e.getRequesterId().equals(requesterId)) {
            throw new BusinessRuleException("Only the requester can rate the runner.");
        }
        if (!e.getStatus().equals(Errand.STATUS_COMPLETED)) {
            throw new BusinessRuleException("Ratings are only allowed after completion.");
        }
        if (stars < 1 || stars > 5) {
            throw new InvalidInputException("Rating must be between 1 and 5 stars.");
        }
        if (ratings.findByErrand(errandId) != null) {
            throw new BusinessRuleException("This errand has already been rated.");
        }
        ratings.add(errandId, e.getRunnerId(), stars, comment);
        return new Rating(errandId, e.getRunnerId(), stars, comment);
    }

    // ---- views ----

    public Errand[] browseOpenErrands() { return errands.findOpen(); }

    public Errand[] myPostedErrands(String requesterId) { return errands.findByRequester(requesterId); }

    public Errand[] myAssignedErrands(String runnerId) { return errands.findByRunner(runnerId); }

    public double myEarnings(String runnerId) { return payments.totalEarnedBy(runnerId); }
    
    public Payment getPaymentForErrand(String errandId) {
        return payments.findByErrand(errandId);
    }

    /** True when payment for this errand is already recorded (paid or unpaid). */
    public boolean isPaymentRecorded(String errandId) {
        return payments.findByErrand(errandId) != null;
    }

    /** True when the recorded payment has been marked as actually paid. */
    public boolean isPaymentMarkedPaid(String errandId) {
        Payment p = payments.findByErrand(errandId);
        return p != null && Payment.STATUS_PAID.equals(p.getStatus());
    }

    /** True when the requester already rated this errand's runner. */
    public boolean isRated(String errandId) {
        return ratings.findByErrand(errandId) != null;
    }

    /** The rating given for this errand, or null when not rated yet. */
    public Rating ratingFor(String errandId) {
        return ratings.findByErrand(errandId);
    }

    public double getRunnerAverageRating(String runnerId) {
        double sum = 0.0;
        int count = 0;
        for (Errand e : myAssignedErrands(runnerId)) {
            Rating r = ratingFor(e.getErrandId());
            if (r != null) {
                sum += r.getStars(); // If Rating uses getScore() or getRating(), adjust here
                count++;
            }
        }
        return (count == 0) ? 0.0 : (sum / count);
    }
    
    // ---- smart search (runner browse filters) ----

    /**
     * Filters open errands by keyword (category+description, case-insensitive),
     * payment range (0 = unbounded side), pickup location (null/empty = any)
     * and urgency; drops the excludeRequesterId user's own errands.
     * Result ordered by payment descending.
     */
    public Errand[] searchErrands(String keyword, double minPay, double maxPay,
                                   String pickup, boolean urgentOnly, String excludeRequesterId) {
        Errand[] open = errands.findOpen();
        Errand[] temp = new Errand[open.length];
        int n = 0;
        for (int i = 0; i < open.length; i++) {
            Errand e = open[i];
            if (excludeRequesterId != null && excludeRequesterId.equals(e.getRequesterId())) continue;
            if (keyword != null && !keyword.trim().isEmpty()) {
                String hay = (e.getCategory() + " " + e.getDescription()).toLowerCase();
                if (!hay.contains(keyword.trim().toLowerCase())) continue;
            }
            if (minPay > 0 && e.getPayment() < minPay) continue;
            if (maxPay > 0 && e.getPayment() > maxPay) continue;
            if (pickup != null && !pickup.trim().isEmpty() && !pickup.equalsIgnoreCase(e.getPickupLocation())) continue;
            if (urgentOnly && !e.isUrgent()) continue;
            temp[n++] = e;
        }

        // selection sort by payment descending (plain loops, no Collections)
        for (int i = 0; i < n - 1; i++) {
            int best = i;
            for (int j = i + 1; j < n; j++) {
                if (temp[j].getPayment() > temp[best].getPayment()) best = j;
            }
            if (best != i) {
                Errand t = temp[i]; temp[i] = temp[best]; temp[best] = t;
            }
        }

        Errand[] result = new Errand[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
    }

    // ---- in-app chat (requester + assigned runner, from acceptance onward) ----

    /** True when a runner is assigned and the errand is Accepted (chat is
     *  live during the job; once Completed the conversation is closed). */
    public boolean isChatOpen(Errand e) {
        return e != null
                && e.getRunnerId() != null && !e.getRunnerId().isEmpty()
                && Errand.STATUS_ACCEPTED.equals(e.getStatus());
    }

    /** Sends a message in the errand's thread; sender must be a chat participant. */
    public void sendMessage(String senderId, String errandId, String text)
            throws ErrandNotFoundException, BusinessRuleException, InvalidInputException {
        Errand e = requireErrand(errandId);
        Validator.requireText(text, "Message");
        boolean isRequester = e.getRequesterId().equals(senderId);
        boolean isAssignedRunner = senderId.equals(e.getRunnerId());
        if (!isRequester && !isAssignedRunner) {
            throw new BusinessRuleException(
                    "Only the requester and the assigned runner can chat about this errand.");
        }
        if (!isChatOpen(e)) {
            throw new BusinessRuleException(
                    "Chat is open while the errand is Accepted (status: " + e.getStatus() + ").");
        }
        messages.add(errandId, senderId, text);
    }

    /** Message thread for the requester side. */
    public Message[] messagesFor(String errandId, String requesterId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        if (!e.getRequesterId().equals(requesterId)) {
            throw new BusinessRuleException("Only the requester can read this errand's chat.");
        }
        return messages.findByErrand(errandId);
    }

    /** Message thread for the assigned runner side. */
    public Message[] messagesForRunner(String errandId, String runnerId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        if (!runnerId.equals(e.getRunnerId())) {
            throw new BusinessRuleException("Only the assigned runner can read this errand's chat.");
        }
        return messages.findByErrand(errandId);
    }

    // ---- saved errands (runner bookmarks) ----

    public boolean isSavedBy(String runnerId, String errandId) {
        return saved.isSaved(runnerId, errandId);
    }

    public void saveErrand(String runnerId, String errandId) {
        saved.add(runnerId, errandId);
    }

    public void unsaveErrand(String runnerId, String errandId) {
        saved.remove(runnerId, errandId);
    }

    /** The runner's saved errands as Errand objects, in save order. */
    public Errand[] savedErrandsFor(String runnerId) {
        String[] ids = saved.errandIdsFor(runnerId);
        Errand[] temp = new Errand[ids.length];
        int n = 0;
        for (int i = 0; i < ids.length; i++) {
            Errand e = errands.findById(ids[i]);
            if (e != null) temp[n++] = e;
        }
        Errand[] result = new Errand[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
    }

    // ---- weekly runner performance reports ----

    /**
     * Generates (or re-serves, when nothing changed) the runner's weekly
     * performance report: deterministic stats + AI narrative/tips, saved
     * as reports/report_<id>_<weekStart>.txt (+ .html twin) and synced to
     * the cloud "reports" store (one record per runner - the latest one).
     * Returns the finished WeeklyReport.
     */
    public WeeklyReport generateWeeklyReport(String runnerId) throws BusinessRuleException {
        User runner = users.findById(runnerId);
        if (runner == null) throw new BusinessRuleException("Runner not found: " + runnerId);
        if (!runner.isRunnerRoleActive()) {
            throw new BusinessRuleException(
                    "You are currently in Requester mode. Switch to Runner role to generate a runner report.");
        }
        return reports.generateWeeklyReport(runnerId, runner.getName());
    }

    /** True when the runner has a stored (latest) report to view. */
    public boolean hasLatestReport(String runnerId) {
        return reportStore.hasLatest(runnerId);
    }

    /** The stored report's weekStart ("2026-12-06"), or null when none. */
    public String latestReportWeek(String runnerId) {
        return reportStore.latestWeek(runnerId);
    }

    /**
     * Loads the runner's stored latest report for viewing (no AI call,
     * no regeneration); null when the runner has no report.
     */
    public WeeklyReport loadLatestReport(String runnerId) throws BusinessRuleException {
        User runner = users.findById(runnerId);
        if (runner == null) throw new BusinessRuleException("Runner not found: " + runnerId);
        String[] record = reportStore.loadLatestRecord(runnerId);
        if (record == null) return null;
        WeeklyReport parsed = reports.viewStoredReport(runnerId, runner.getName(), record);
        if (parsed == null) {
            throw new BusinessRuleException("Stored report could not be read - generate it again.");
        }
        return parsed;
    }

    // ---- urgent flag ----

    public boolean isUrgent(String errandId) {
        Errand e = errands.findById(errandId);
        return e != null && e.isUrgent();
    }

    private Errand requireErrand(String errandId) throws ErrandNotFoundException {
        Errand e = errands.findById(errandId);
        if (e == null) throw new ErrandNotFoundException(errandId);
        return e;
    }
}
