package com.strawberryespresso.controller;

import com.strawberryespresso.cloud.CloudSync;
import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Payment;

/**
 * Manages simulated payments in plain arrays (no Collections).
 * Persists to payments.txt: errandId|requesterId|runnerId|amount|status
 * Every save also mirrors changed records to the cloud (CloudSync) -
 * payments are the source of truth for runner earnings history.
 */
public class PaymentController {

    private boolean pushSuppressed = false; // true during saveMerged

    private static final String FILE = "data/payments.txt";
    private static final String STORE = "payments";

    private Payment[] payments;
    private int paymentCount;
    private long[] updated;      // per-record updatedAt for cloud sync (LWW)
    private String[] lineCache;  // last-written txt line per record

    public PaymentController() {
        payments = new Payment[200];
        paymentCount = 0;
        updated = new long[200];
        lineCache = new String[200];
        load();
    }

    public int getPaymentCount() { return paymentCount; }

    public Payment record(String errandId, String requesterId, String runnerId, double amount) {
        if (paymentCount >= payments.length) return null;
        Payment p = new Payment(errandId, requesterId, runnerId, amount);
        payments[paymentCount++] = p;
        save();
        return p;
    }

    /** Loop-based lookup by errand id; null if not recorded. */
    public Payment findByErrand(String errandId) {
        for (int i = 0; i < paymentCount; i++) {
            if (payments[i].getErrandId().equals(errandId)) return payments[i];
        }
        return null;
    }

    public Payment markPaid(String errandId) {
        Payment p = findByErrand(errandId);
        if (p != null && Payment.STATUS_UNPAID.equals(p.getStatus())) {
            p.markPaid();
            save();
        }
        return p;
    }

    /** Total amount a runner has been paid (earnings display). */
    public double totalEarnedBy(String runnerId) {
        double total = 0.0;
        for (int i = 0; i < paymentCount; i++) {
            if (runnerId.equals(payments[i].getRunnerId())
                    && Payment.STATUS_PAID.equals(payments[i].getStatus())) {
                total += payments[i].getAmount();
            }
        }
        return total;
    }

    // ---- persistence ----

    private void load() {
        String[] lines = TextFileUtil.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] f = TextFileUtil.splitFields(line);
            if (f.length < 5) continue;
            try {
                Payment p = new Payment(f[0], f[1], f[2], Double.parseDouble(f[3].trim()));
                if (Payment.STATUS_PAID.equals(f[4])) p.markPaid();
                payments[paymentCount] = p;
                lineCache[paymentCount] = line;
                paymentCount++;
            } catch (NumberFormatException e) {
                // skip malformed line
            }
        }
    }

    void save() {
        String[] lines = new String[paymentCount];
        String[] ids = new String[paymentCount];
        long[] stamps = new long[paymentCount];
        long now = System.currentTimeMillis();
        for (int i = 0; i < paymentCount; i++) {
            Payment p = payments[i];
            lines[i] = TextFileUtil.joinFields(new String[] {
                    p.getErrandId(), p.getRequesterId(), p.getRunnerId(),
                    String.valueOf(p.getAmount()), p.getStatus()});
            if (lineCache[i] == null || !lineCache[i].equals(lines[i])) {
                updated[i] = now;
                lineCache[i] = lines[i];
            }
            ids[i] = p.getErrandId();
            stamps[i] = updated[i];
        }
        TextFileUtil.writeLines(FILE, lines);
        if (!pushSuppressed) CloudSync.pushAll(STORE, ids, lines, stamps);
    }

    /** Cloud pull support: replace-or-append one merged payment line. */
    public void applyCloudRecord(String id, String line) {
        String[] f = TextFileUtil.splitFields(line);
        if (f.length < 5) return;
        try {
            Payment p = new Payment(id, f[1], f[2], Double.parseDouble(f[3].trim()));
            if (Payment.STATUS_PAID.equals(f[4])) p.markPaid();
            for (int i = 0; i < paymentCount; i++) {
                if (payments[i].getErrandId().equals(id)) {
                    payments[i] = p;
                    lineCache[i] = line;
                    return;
                }
            }
            if (paymentCount >= payments.length) return;
            payments[paymentCount] = p;
            lineCache[paymentCount] = line;
            paymentCount++;
        } catch (NumberFormatException e) {
            // skip malformed record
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
