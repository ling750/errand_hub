package com.strawberryespresso.controller;

import com.strawberryespresso.cloud.CloudSync;
import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Errand;

/**
 * Manages errands in plain arrays (no Collections). Persists to errands.txt:
 * errandId|requesterId|runnerId|category|description|pickupLocation|dropoffLocation|deadline|payment|status|urgent|completedAt
 * (completedAt is "yyyy-MM-dd HH:mm", empty unless Completed; legacy lines
 * without fields 11/12 load fine). Every save also mirrors changed records
 * to the cloud (CloudSync) so all machines converge on the same errand
 * history (last-write-wins).
 */
public class ErrandController {

    private boolean pushSuppressed = false; // true during saveMerged

    private static final String FILE = "data/errands.txt";
    private static final String STORE = "errands";

    private Errand[] errands;
    private int errandCount;
    private int nextId;
    private long[] updated;      // per-record updatedAt for cloud sync (LWW)
    private String[] lineCache;  // last-written txt line per record; null = new

    public ErrandController() {
        errands = new Errand[200];
        errandCount = 0;
        nextId = 1;
        updated = new long[200];
        lineCache = new String[200];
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
        e.setCompletedAt(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm")
                .format(new java.util.Date()));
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
            // legacy lines without fields 11/12 load as not urgent, no completedAt
            boolean urgent = f.length >= 11 && "1".equals(f[10].trim());
            Errand e = new Errand(f[0], f[1], f[3], f[4], f[5], f[6], f[7],
                                  parsePayment(f[8]), urgent);
            e.setRunnerId(f[2]);
            e.setStatus(f[9]);
            if (f.length >= 12) e.setCompletedAt(f[11].trim());
            errands[errandCount] = e;
            lineCache[errandCount] = line; // unchanged since last disk write
            errandCount++;
            // keep nextId ahead of any loaded id like E012
            int num = extractIdNumber(f[0]);
            if (num >= nextId) nextId = num + 1;
        }
    }

    void save() {
        String[] lines = new String[errandCount];
        String[] ids = new String[errandCount];
        long[] stamps = new long[errandCount];
        long now = System.currentTimeMillis();
        for (int i = 0; i < errandCount; i++) {
            Errand e = errands[i];
            lines[i] = TextFileUtil.joinFields(new String[] {
                    e.getErrandId(), e.getRequesterId(), e.getRunnerId() == null ? "" : e.getRunnerId(),
                    e.getCategory(), e.getDescription(), e.getPickupLocation(),
                    e.getDropoffLocation(), e.getDeadline(),
                    String.valueOf(e.getPayment()), e.getStatus(),
                    e.isUrgent() ? "1" : "0", e.getCompletedAt()});
            // stamp + push only records whose line actually changed
            if (lineCache[i] == null || !lineCache[i].equals(lines[i])) {
                updated[i] = now;
                lineCache[i] = lines[i];
            }
            ids[i] = e.getErrandId();
            stamps[i] = updated[i];
        }
        TextFileUtil.writeLines(FILE, lines);
        if (!pushSuppressed) CloudSync.pushAll(STORE, ids, lines, stamps);
    }

    /**
     * Cloud pull support: applies one merged record line (full txt format),
     * updating an existing errand or appending a new one. Called by
     * ErrandHubService after a startup merge, before the txt is rewritten.
     */
    public void applyCloudRecord(String id, String line) {
        String[] f = TextFileUtil.splitFields(line);
        if (f.length < 10) return;
        boolean urgent = f.length >= 11 && "1".equals(f[10].trim());
        String completedAt = f.length >= 12 ? f[11].trim() : "";
        for (int i = 0; i < errandCount; i++) {
            if (errands[i].getErrandId().equals(id)) {
                Errand e = errands[i];
                e.setRunnerId(f[2]);
                e.setCategory(f[3]);
                e.setDescription(f[4]);
                e.setPickupLocation(f[5]);
                e.setDropoffLocation(f[6]);
                e.setDeadline(f[7]);
                e.setPayment(parsePayment(f[8]));
                e.setStatus(f[9]);
                e.setUrgent(urgent);
                e.setCompletedAt(completedAt);
                lineCache[i] = line;
                return;
            }
        }
        if (errandCount >= errands.length) return;
        Errand e = new Errand(id, f[1], f[3], f[4], f[5], f[6], f[7],
                              parsePayment(f[8]), urgent);
        e.setRunnerId(f[2]);
        e.setStatus(f[9]);
        e.setCompletedAt(completedAt);
        errands[errandCount] = e;
        lineCache[errandCount] = line;
        errandCount++;
        int num = extractIdNumber(id);
        if (num >= nextId) nextId = num + 1;
    }

    /** Current line image of one errand (for building the local merge input). */
    public String lineAt(int i) {
        String[] lines = new String[errandCount];
        for (int k = 0; k < errandCount; k++) lines[k] = lineOf(errands[k]);
        return i < errandCount ? lines[i] : null;
    }

    private String lineOf(Errand e) {
        return TextFileUtil.joinFields(new String[] {
                e.getErrandId(), e.getRequesterId(), e.getRunnerId() == null ? "" : e.getRunnerId(),
                e.getCategory(), e.getDescription(), e.getPickupLocation(),
                e.getDropoffLocation(), e.getDeadline(),
                String.valueOf(e.getPayment()), e.getStatus(),
                e.isUrgent() ? "1" : "0", e.getCompletedAt()});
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

    /**
     * Cloud-sync support: rewrites the local txt AND pushes records the
     * cloud has never seen (bootstrap of a fresh database). Changed
     * records push normally; unchanged ones only bootstrap once.
     */
    void syncAll() {
        save();
    }

    /**
     * Cloud-merge support: rewrites the local txt after a startup cloud
     * merge WITHOUT pushing (records came from the cloud; their stamps
     * stay unchanged so they are not bounced back).
     */
    void saveMerged() {
        pushSuppressed = true;
        try {
            save();
        } finally {
            pushSuppressed = false;
        }
    }
}
