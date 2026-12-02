package com.strawberryespresso.controller;

import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.MatchResult;
import com.strawberryespresso.model.Payment;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.User;

/**
 * Facade over the controllers implementing the 10-step errand workflow with
 * enforced business rules. The console menu (Phase 4) and GUI (Phase 4) both
 * call ONLY this class, keeping them thin clients of the Java backend.
 *
 * Workflow: create -> (planner: Phase 3) -> match -> accept -> requester
 * confirm -> runner start -> runner complete -> payment -> rating.
 */
public class ErrandHubService {

    private final UserController users;
    private final ErrandController errands;
    private final RatingController ratings;
    private final PaymentController payments;
    private final MatchingService matching;

    public ErrandHubService() {
        users = new UserController();
        errands = new ErrandController();
        ratings = new RatingController();
        payments = new PaymentController();
        matching = new MatchingService(users, errands, ratings);
    }

    // ---- step 0: account management ----

    public User register(String userId, String name, String password,
                         boolean asRunner, String baseLocation) throws InvalidInputException {
        Validator.requireUserId(userId);
        Validator.requireText(name, "Name");
        Validator.requireText(password, "Password");
        if (password.length() < 6) {
            throw new InvalidInputException("Password must be at least 6 characters.");
        }
        if (!CampusMap.isKnownLocation(baseLocation)) {
            throw new InvalidInputException(
                    "Base location must be one of: " + String.join(", ", CampusMap.getLandmarks()));
        }
        if (!users.register(userId, name, password, asRunner)) {
            throw new InvalidInputException("User ID '" + userId + "' is already taken.");
        }
        User u = users.findById(userId);
        u.setBaseLocation(baseLocation);
        users.save();
        return u;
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

    public boolean setAvailability(String userId, boolean available) {
        return users.setAvailability(userId, available);
    }

    // ---- steps 1-2: create errand (planner comes in Phase 3) ----

    public Errand createErrand(String requesterId, String category, String description,
                               String pickup, String dropoff, String deadline,
                               double payment) throws InvalidInputException, BusinessRuleException {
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
        if (!CampusMap.isKnownLocation(dropoff)) {
            throw new InvalidInputException(
                    "Drop-off location must be one of: " + String.join(", ", CampusMap.getLandmarks()));
        }
        Validator.requireFutureDate(deadline, "Deadline");
        if (payment <= 0 || payment > 500) {
            throw new InvalidInputException("Payment must be between RM 0 and RM 500.");
        }
        if (pickup.equalsIgnoreCase(dropoff)) {
            throw new InvalidInputException("Pickup and drop-off cannot be the same location.");
        }

        return errands.create(requesterId, category, description, pickup, dropoff, deadline, payment);
    }

    // ---- steps 3-4: matching (deterministic; AI rewrites explanations in Phase 3) ----

    public MatchResult[] recommendRunners(String errandId) throws ErrandNotFoundException {
        Errand e = errands.findById(errandId);
        if (e == null) throw new ErrandNotFoundException(errandId);
        return matching.rankRunners(e);
    }

    // ---- step 5: runner accepts ----

    public void acceptErrand(String runnerId, String errandId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        User runner = users.findById(runnerId);
        if (runner == null) throw new BusinessRuleException("Runner not found: " + runnerId);
        if (runner.isRunnerRoleActive() == false) {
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

    // ---- step 6: requester confirms acceptance ----

    public void confirmAcceptance(String requesterId, String errandId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        if (!e.getRequesterId().equals(requesterId)) {
            throw new BusinessRuleException("Only the requester who posted this errand can confirm.");
        }
        if (!errands.confirmAcceptance(errandId, requesterId)) {
            throw new BusinessRuleException(
                    "Errand " + errandId + " cannot be confirmed now (status: " + e.getStatus() + ").");
        }
    }

    // ---- step 7: runner updates status ----

    public void startErrand(String runnerId, String errandId)
            throws ErrandNotFoundException, BusinessRuleException {
        Errand e = requireErrand(errandId);
        if (!e.getRunnerId().equals(runnerId)) {
            throw new BusinessRuleException("Only the assigned runner can start this errand.");
        }
        if (!errands.startErrand(errandId, runnerId)) {
            throw new BusinessRuleException(
                    "Errand " + errandId + " cannot start now (status: " + e.getStatus() + ").");
        }
    }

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

    private Errand requireErrand(String errandId) throws ErrandNotFoundException {
        Errand e = errands.findById(errandId);
        if (e == null) throw new ErrandNotFoundException(errandId);
        return e;
    }
}
