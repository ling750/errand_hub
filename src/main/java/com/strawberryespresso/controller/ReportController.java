package com.strawberryespresso.controller;

import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.Payment;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.Runner;

/**
 * Generates text reports and saves them to files (course requirement:
 * generated reports must be saved to file).
 */
public class ReportController {

    /**
     * Runner earnings report: one file per runner, covering completed errands,
     * payments received and ratings. Returns the file path written.
     */
    public String generateRunnerReport(Runner runner, Errand[] completedErrands,
                                       Payment[] payments, Rating[] ratings) {
        String path = "reports/report_" + runner.getUserId() + ".txt";

        int lineCount = 8 + completedErrands.length + payments.length + ratings.length;
        String[] lines = new String[lineCount];
        int i = 0;

        lines[i++] = "===============================================";
        lines[i++] = "  RUNNER REPORT - " + runner.getName() + " (" + runner.getUserId() + ")";
        lines[i++] = "===============================================";
        lines[i++] = "";
        lines[i++] = "COMPLETED ERRANDS (" + completedErrands.length + ")";
        for (int j = 0; j < completedErrands.length; j++) {
            Errand e = completedErrands[j];
            lines[i++] = "  " + e.getErrandId() + " | " + e.getCategory()
                    + " | " + e.getDropoffLocation() + " | " + e.getStatus();
        }
        lines[i++] = "";
        lines[i++] = "PAYMENTS (" + payments.length + ")";
        for (int j = 0; j < payments.length; j++) {
            Payment p = payments[j];
            lines[i++] = "  " + p.getErrandId() + " | RM " + p.getAmount()
                    + " | " + p.getStatus();
        }
        lines[i++] = "";
        lines[i++] = "RATINGS (" + ratings.length + ")";
        for (int j = 0; j < ratings.length; j++) {
            Rating r = ratings[j];
            lines[i++] = "  " + r.getErrandId() + " | " + r.getStars()
                    + " stars | " + r.getComment();
        }

        // trim in case counts shifted while building
        String[] out = new String[i];
        for (int j = 0; j < i; j++) out[j] = lines[j];
        TextFileUtil.writeLines(path, out);
        return path;
    }
}
