package com.strawberryespresso.controller;

import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Payment;

/**
 * Manages simulated payments in plain arrays (no Collections).
 * Persists to payments.txt: errandId|requesterId|runnerId|amount|status
 */
public class PaymentController {

    private static final String FILE = "data/payments.txt";

    private Payment[] payments;
    private int paymentCount;

    public PaymentController() {
        payments = new Payment[200];
        paymentCount = 0;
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
                payments[paymentCount++] = p;
            } catch (NumberFormatException e) {
                // skip malformed line
            }
        }
    }

    private void save() {
        String[] lines = new String[paymentCount];
        for (int i = 0; i < paymentCount; i++) {
            Payment p = payments[i];
            lines[i] = TextFileUtil.joinFields(new String[] {
                    p.getErrandId(), p.getRequesterId(), p.getRunnerId(),
                    String.valueOf(p.getAmount()), p.getStatus()});
        }
        TextFileUtil.writeLines(FILE, lines);
    }
}
