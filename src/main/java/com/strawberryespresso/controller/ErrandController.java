package com.strawberryespresso.controller;

import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Errand;

/**
 * Manages errands in plain arrays (no Collections). Persists to errands.txt:
 * errandId|requesterId|runnerId|category|description|pickupLocation|dropoffLocation|deadline|payment|status|urgent
 */
public class ErrandController {

    private static final String FILE = "data/errands.txt";

    private Errand[] errands;
    private int errandCount;
    private int nextId;

    public ErrandController() {
        errands = new Errand[200];
        errandCount = 0;
        nextId = 1;
        load();
    }

    public int getErrandCount() { return errandCount; }

    public Errand create(String requesterId, String category, String description,
                         String pickup, String dropoff, String deadline, double payment) {
        return create(requesterId, category, description, pickup, dropoff, deadline, payment, false);
    }

    public Errand create(String requesterId, String category, String description,
                         String pickup, String dropoff, String deadline, double payment,
                         boolean urgent) {
        if (errandCount >= errands.length) return null;
        Errand e = new Errand(String.format("E%03d", nextId++), requesterId, category,
                              description, pickup, dropoff, deadline, payment, urgent);
        errands[errandCount++] = e;
        save();
        return e;
    }

    /** Loop-based search by id; returns null if not found. */
    public Errand findById(String errandId) {
        for (int i = 0; i < errandCount; i++) {
            if (errands[i].getErrandId().equals(errandId)) return errands[i];
        }
        return null;
    }

    /** Errands posted by a requester, in posting order. */
    public Errand[] findByRequester(String requesterId) {
        return collectMatching(requesterId, false);
    }

    /** Errands assigned to a runner. */
    public Errand[] findByRunner(String runnerId) {
        return collectMatching(runnerId, true);
    }

    /** Errands still Pending, i.e. open for runners to browse and accept. */
    public Errand[] findOpen() {
        Errand[] temp = new Errand[errandCount];
        int n = 0;
        for (int i = 0; i < errandCount; i++) {
            if (Errand.STATUS_PENDING.equals(errands[i].getStatus())
                    && (errands[i].getRunnerId() == null || errands[i].getRunnerId().isEmpty())) {
                temp[n++] = errands[i];
            }
        }
        return trim(temp, n);
    }

    private Errand[] collectMatching(String userId, boolean byRunner) {
        Errand[] temp = new Errand[errandCount];
        int n = 0;
        for (int i = 0; i < errandCount; i++) {
            boolean match = byRunner
                    ? userId.equals(errands[i].getRunnerId())
                    : userId.equals(errands[i].getRequesterId());
            if (match) temp[n++] = errands[i];
        }
        return trim(temp, n);
    }

    private Errand[] trim(Errand[] temp, int n) {
        Errand[] result = new Errand[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
    }

    public Errand[] getAll() {
        return trim(errands, errandCount);
    }

    /** Count of errands currently assigned to a runner (workload for matching). */
    public int countActiveByRunner(String runnerId) {
        int n = 0;
        for (int i = 0; i < errandCount; i++) {
            String st = errands[i].getStatus();
            if (runnerId.equals(errands[i].getRunnerId())
                    && Errand.STATUS_ACCEPTED.equals(st)) {
                n++;
            }
        }
        return n;
    }

    /**
     * Assigns a runner and moves Pending -> Accepted. All state changes must
     * go through these lifecycle methods so every change is persisted.
     */
    /** Runner accepts: Pending -> Accepted. */
    public boolean assignRunner(String errandId, String runnerId) {
        Errand e = findById(errandId);
        if (e == null) return false;
        if (!Errand.STATUS_PENDING.equals(e.getStatus())) return false;
        e.setRunnerId(runnerId);
        e.setStatus(Errand.STATUS_ACCEPTED);
        save();
        return true;
    }

    /** Runner marks the job done: Accepted -> Completed. */
    public boolean completeErrand(String errandId, String runnerId) {
        Errand e = findById(errandId);
        if (e == null || !runnerId.equals(e.getRunnerId())) return false;
        if (!Errand.STATUS_ACCEPTED.equals(e.getStatus())) return false;
        e.setStatus(Errand.STATUS_COMPLETED);
        save();
        return true;
    }

    /** Requester cancels: Pending/Accepted -> Cancelled (runner cleared). */
    public boolean cancelErrand(String errandId, String requesterId) {
        Errand e = findById(errandId);
        if (e == null || !requesterId.equals(e.getRequesterId())) return false;
        if (!Errand.STATUS_PENDING.equals(e.getStatus())
                && !Errand.STATUS_ACCEPTED.equals(e.getStatus())) {
            return false;
        }
        e.setStatus(Errand.STATUS_CANCELLED);
        e.setRunnerId("");
        save();
        return true;
    }

    // ---- persistence ----

    private void load() {
        String[] lines = TextFileUtil.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] f = TextFileUtil.splitFields(line);
            if (f.length < 10) continue;
            // legacy lines without field 11 load as not urgent
            boolean urgent = f.length >= 11 && "1".equals(f[10].trim());
            Errand e = new Errand(f[0], f[1], f[3], f[4], f[5], f[6], f[7],
                                  parsePayment(f[8]), urgent);
            e.setRunnerId(f[2]);
            e.setStatus(f[9]);
            errands[errandCount++] = e;
            // keep nextId ahead of any loaded id like E012
            int num = extractIdNumber(f[0]);
            if (num >= nextId) nextId = num + 1;
        }
    }

    void save() {
        String[] lines = new String[errandCount];
        for (int i = 0; i < errandCount; i++) {
            Errand e = errands[i];
            lines[i] = TextFileUtil.joinFields(new String[] {
                    e.getErrandId(), e.getRequesterId(), e.getRunnerId() == null ? "" : e.getRunnerId(),
                    e.getCategory(), e.getDescription(), e.getPickupLocation(),
                    e.getDropoffLocation(), e.getDeadline(),
                    String.valueOf(e.getPayment()), e.getStatus(),
                    e.isUrgent() ? "1" : "0"});
        }
        TextFileUtil.writeLines(FILE, lines);
    }

    private double parsePayment(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private int extractIdNumber(String errandId) {
        // "E012" -> 12; tolerates ids without digits.
        String digits = "";
        for (int i = 0; i < errandId.length(); i++) {
            char c = errandId.charAt(i);
            if (c >= '0' && c <= '9') digits += c;
        }
        if (digits.isEmpty()) return 0;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
