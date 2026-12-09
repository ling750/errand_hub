package com.strawberryespresso.controller;

import com.strawberryespresso.ai.AIHelper;
import com.strawberryespresso.ai.AIServiceException;
import com.strawberryespresso.ai.JsonUtil;
import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.Payment;
import com.strawberryespresso.model.Rating;
import com.strawberryespresso.model.User;
import com.strawberryespresso.model.WeeklyReport;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/**
 * Weekly runner performance reports. One report per calendar week
 * (Sunday -> Saturday), covering only errands COMPLETED inside that week.
 *
 * The store keeps ONE report per runner - the latest one. Generating
 * overwrites it (files and store record); a data signature summarising
 * the week's underlying numbers short-circuits unchanged weeks: the
 * stored report is re-served verbatim and the AI is NOT called again.
 *
 * Java computes every number (course rule: the LLM never decides data);
 * the AI only writes a narrative paragraph and coaching tips from the
 * computed fact sheet, with a deterministic fallback when offline.
 *
 * Output: reports/report_<runnerId>_<weekStart>.txt (course-required
 * persistence) plus a styled HTML twin (base64 avatar, inline SVG charts,
 * no external assets) and a cloud record in the "reports" store so the
 * latest report syncs across machines.
 */
public class ReportService {

    private static final SimpleDateFormat FILE_DATE = new SimpleDateFormat("yyyy-MM-dd");
    private static final SimpleDateFormat COMPLETION_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm");

    private final AIHelper ai;   // null when the AI service is offline
    private final ErrandController errands;
    private final PaymentController payments;
    private final RatingController ratings;
    private final UserController users;
    private final ReportStore store;

    public ReportService(AIHelper ai, ErrandController errands,
                         PaymentController payments, RatingController ratings,
                         UserController users, ReportStore store) {
        this.ai = ai;
        this.errands = errands;
        this.payments = payments;
        this.ratings = ratings;
        this.users = users;
        this.store = store;
    }

    /**
     * Generates (or re-serves) the current week's report for one runner.
     * Returns the finished WeeklyReport; never throws for data reasons -
     * an empty week simply produces a report full of zeros.
     *
     * If the stored report was made this week and the underlying data
     * signature has not changed, the stored report is returned as-is
     * (unchanged=true) and the AI is never called.
     */
    public WeeklyReport generateWeeklyReport(String runnerId, String runnerName) {
        // current calendar week: Sunday 00:00 -> Saturday 23:59:59
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY);
        Date weekStart = cal.getTime();
        Date weekEnd = new Date(weekStart.getTime() + 7L * 24 * 60 * 60 * 1000 - 1);
        String startStr = FILE_DATE.format(weekStart);
        String endStr = FILE_DATE.format(weekEnd);

        // ---- deterministic stats over this week's completed errands ----
        Stats s = computeStats(runnerId, weekStart, weekEnd);
        String signature = signature(startStr, s);

        // ---- no-changes short-circuit: same week + same data = stored report ----
        String[] stored = store.loadLatestRecord(runnerId);
        if (stored != null && startStr.equals(stored[0]) && signature.equals(stored[1])) {
            WeeklyReport parsed = parseStoredReport(runnerId, runnerName, stored);
            if (parsed != null) {
                return parsed;
            }
            // unparseable legacy record: fall through and regenerate over it
        }

        // ---- week-over-week: read the PREVIOUS week's report if it exists ----
        Calendar prevCal = Calendar.getInstance();
        prevCal.setTime(weekStart);
        prevCal.add(Calendar.DATE, -7);
        String prevStart = FILE_DATE.format(prevCal.getTime());
        String[] prev = loadStoredWeek(runnerId, prevStart);
        double prevEarnings = Double.NaN;
        int prevCompleted = -1;
        double prevRating = Double.NaN;
        if (prev != null) {
            for (int i = 0; i < prev.length - 1; i++) {
                if (prev[i] == null) continue;
                if (prev[i].startsWith("Earnings paid:")) {
                    prevEarnings = parseRm(prev[i].substring("Earnings paid:".length()));
                } else if (prev[i].startsWith("Errands completed:")) {
                    prevCompleted = parseIntSafe(prev[i].substring("Errands completed:".length()));
                } else if (prev[i].startsWith("Average rating:")) {
                    String v = prev[i].substring("Average rating:".length()).trim();
                    int slash = v.indexOf('/');
                    if (slash > 0) prevRating = parseDoubleSafe(v.substring(0, slash));
                }
            }
        }

        // ---- AI narrative + tips (fallback text when offline) ----
        String narrative = fallbackNarrative(runnerName, s.earnings, s.completed,
                s.avgRating, startStr, endStr);
        String[] tips = fallbackTips(s.completed, s.earnings);
        boolean aiUsed = false;
        if (ai != null) {
            String[] aiText = askAi(runnerName, startStr, endStr, s.earnings, s.pending,
                    s.completed, s.avgRating, s.ratingN,
                    s.cats, s.catAmounts, s.catCounts, s.nCats, prevEarnings);
            if (aiText != null) {
                narrative = aiText[0];
                tips = new String[] {aiText[1], aiText[2], aiText[3]};
                aiUsed = true;
            }
        }

        long now = System.currentTimeMillis();
        boolean refreshed = stored != null && startStr.equals(stored[0]);
        WeeklyReport report = new WeeklyReport(runnerId, runnerName, startStr, endStr,
                refreshed, false,
                s.earnings, s.pending, s.completed, s.avgRating, s.ratingN, s.undated,
                trim(s.cats, s.nCats), s.catAmounts, s.catCounts,
                trim(s.actIds, s.nAct), trim(s.actCats, s.nAct), trim(s.actRoutes, s.nAct),
                trim(s.actAmounts, s.nAct), trim(s.actDone, s.nAct), s.nAct,
                trim(s.ratingStars, s.nRatings), trim(s.ratingComments, s.nRatings), s.nRatings,
                prevEarnings, prevCompleted, prevRating,
                narrative, tips, aiUsed, now);

        persistReport(report);
        return report;
    }

    // ---- stats + signature ----

    /** Plain-array bundle of everything computed for one report week. */
    private static final class Stats {
        double earnings;
        double pending;
        int completed;
        double avgRating;
        int ratingN;
        int undated;
        String[] cats = new String[0];
        double[] catAmounts = new double[0];
        int[] catCounts = new int[0];
        int nCats;
        String[] actIds = new String[0];
        String[] actCats = new String[0];
        String[] actRoutes = new String[0];
        String[] actAmounts = new String[0];
        String[] actDone = new String[0];
        int nAct;
        String[] ratingStars = new String[0];
        String[] ratingComments = new String[0];
        int nRatings;
    }

    /**
     * Buckets the runner's completed errands by completion date and
     * computes every number the report shows (loop search, no Collections).
     */
    private Stats computeStats(String runnerId, Date weekStart, Date weekEnd) {
        Stats s = new Stats();
        Errand[] mine = errands.findByRunner(runnerId);
        Errand[] week = new Errand[mine.length];
        int nWeek = 0;
        for (int i = 0; i < mine.length; i++) {
            Errand e = mine[i];
            if (!Errand.STATUS_COMPLETED.equals(e.getStatus())) continue;
            Date done = parseCompletedAt(e.getCompletedAt());
            if (done == null) {
                s.undated++; // legacy rows: history only, never invented dates
                continue;
            }
            if (!done.before(weekStart) && !done.after(weekEnd)) {
                week[nWeek++] = e;
            }
        }
        s.completed = nWeek;

        s.cats = new String[nWeek];
        s.catAmounts = new double[nWeek];
        s.catCounts = new int[nWeek];
        s.actIds = new String[nWeek];
        s.actCats = new String[nWeek];
        s.actRoutes = new String[nWeek];
        s.actAmounts = new String[nWeek];
        s.actDone = new String[nWeek];
        s.ratingStars = new String[nWeek];
        s.ratingComments = new String[nWeek];

        double ratingSum = 0.0;
        for (int i = 0; i < nWeek; i++) {
            Errand e = week[i];
            Payment p = payments.findByErrand(e.getErrandId());
            if (p != null && Payment.STATUS_PAID.equals(p.getStatus())) {
                s.earnings += p.getAmount();
            } else {
                s.pending += e.getPayment();
            }
            Rating r = ratings.findByErrand(e.getErrandId());
            if (r != null) {
                ratingSum += r.getStars();
                s.ratingN++;
                s.ratingStars[s.nRatings] = r.getStars() + "/5";
                s.ratingComments[s.nRatings] = r.getComment();
                s.nRatings++;
            }
            // category tally (loop search, no map)
            int idx = -1;
            for (int c = 0; c < s.nCats; c++) {
                if (s.cats[c].equals(e.getCategory())) { idx = c; break; }
            }
            if (idx < 0) {
                idx = s.nCats++;
                s.cats[idx] = e.getCategory();
            }
            s.catAmounts[idx] += e.getPayment();
            s.catCounts[idx]++;
            s.actIds[s.nAct] = e.getErrandId();
            s.actCats[s.nAct] = e.getCategory();
            s.actRoutes[s.nAct] = e.getPickupLocation() + " -> " + e.getDropoffLocation();
            s.actAmounts[s.nAct] = WeeklyReport.money(e.getPayment());
            s.actDone[s.nAct] = e.getCompletedAt();
            s.nAct++;
        }
        s.avgRating = s.ratingN == 0 ? 0.0 : ratingSum / s.ratingN;
        return s;
    }

    /**
     * ";"-separated summary of the underlying data (NEVER '|' - pipes are
     * the store's field separator and truncate the record). Any change to
     * the week's completed set, payments, ratings or errand pay changes it.
     */
    private String signature(String weekStart, Stats s) {
        StringBuilder sb = new StringBuilder(96);
        sb.append("w=").append(weekStart);
        sb.append(";e=").append(String.format("%.2f", s.earnings));
        sb.append(";p=").append(String.format("%.2f", s.pending));
        sb.append(";c=").append(s.completed);
        sb.append(";r=").append(s.ratingN == 0 ? "-" : String.format("%.1f", s.avgRating));
        sb.append(";n=").append(s.nRatings);
        return sb.toString();
    }

    // ---- persistence: one file pair per runner ----

    /**
     * Writes the report's txt + html twin and overwrites the store
     * record. Stale files from a DIFFERENT stored week (e.g. the previous
     * week's pair) are deleted so a runner has exactly one file pair.
     */
    private void persistReport(WeeklyReport report) {
        String[] txtLines = buildTxt(report);
        String txtPath = "reports/report_" + report.getRunnerId() + "_"
                + report.getWeekStart() + ".txt";
        String htmlPath = "reports/report_" + report.getRunnerId() + "_"
                + report.getWeekStart() + ".html";
        String[] stored = store.loadLatestRecord(report.getRunnerId());
        if (stored != null && !stored[0].equals(report.getWeekStart())) {
            deleteQuietly("reports/report_" + report.getRunnerId() + "_" + stored[0] + ".txt");
            deleteQuietly("reports/report_" + report.getRunnerId() + "_" + stored[0] + ".html");
        }
        TextFileUtil.writeLines(txtPath, txtLines);
        TextFileUtil.writeLines(htmlPath, buildHtml(report).split("\n"));
        store.saveReport(report.getRunnerId(), report.getWeekStart(),
                signature(report.getWeekStart(), statsOf(report)), txtLines,
                report.getGeneratedAt());
    }

    /**
     * Rebuilds just the signature inputs from a finished report (used by
     * persistReport so the stored signature matches computeStats output).
     */
    private Stats statsOf(WeeklyReport r) {
        Stats s = new Stats();
        s.earnings = r.getEarnings();
        s.pending = r.getPendingAmount();
        s.completed = r.getCompletedCount();
        s.avgRating = r.getAvgRating();
        s.ratingN = r.getRatingCount();
        s.nRatings = r.getRatingCount();
        return s;
    }

    private void deleteQuietly(String path) {
        try {
            java.io.File f = new java.io.File(TextFileUtil.resolve(path));
            if (f.exists()) f.delete();
        } catch (Exception ignored) {
            // best-effort cleanup; a leftover file is harmless
        }
    }

    // ---- reading stored reports back ----

    /** The stored txt lines of one week's report, or null when absent. */
    private String[] loadStoredWeek(String runnerId, String weekStart) {
        String[] record = store.loadLatestRecord(runnerId);
        if (record == null || !weekStart.equals(record[0])) return null;
        String[] body = new String[record.length - 2];
        for (int i = 0; i < body.length; i++) body[i] = record[2 + i];
        return body;
    }

    /**
     * Rebuilds a WeeklyReport for VIEWING from the stored txt lines.
     * Parses the scorecard + narrative + tips written by buildTxt (whose
     * line wording is a stable contract); null when unparseable.
     */
    /** Public viewing entry: parses a stored record ([0]=week,[1]=sig,[2..]=lines). */
    public WeeklyReport viewStoredReport(String runnerId, String runnerName, String[] record) {
        return parseStoredReport(runnerId, runnerName, record);
    }

    private WeeklyReport parseStoredReport(String runnerId, String runnerName,
                                           String[] record) {
        String weekStart = record[0];
        String[] lines = new String[record.length - 2];
        for (int i = 0; i < lines.length; i++) lines[i] = record[2 + i];

        double earnings = 0.0;
        double pending = 0.0;
        int completed = 0;
        double avgRating = 0.0;
        int ratingCount = 0;
        boolean aiUsed = false;
        String narrative = "";
        String[] tips = new String[0];
        // activity rows re-parsed from the stable txt activity section
        String[] actIds = new String[lines.length];
        String[] actCats = new String[lines.length];
        String[] actRoutes = new String[lines.length];
        String[] actAmounts = new String[lines.length];
        String[] actDone = new String[lines.length];
        int nAct = 0;

        int section = 0; // 0=none 1=narrative 2=tips 3=activity
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("Earnings paid:")) {
                earnings = parseRm(line.substring("Earnings paid:".length()));
            } else if (line.startsWith("Awaiting payment:")) {
                pending = parseRm(line.substring("Awaiting payment:".length()));
            } else if (line.startsWith("Errands completed:")) {
                completed = parseIntSafe(line.substring("Errands completed:".length()));
            } else if (line.startsWith("Average rating:")) {
                String v = line.substring("Average rating:".length()).trim();
                int slash = v.indexOf('/');
                if (slash > 0) {
                    avgRating = parseDoubleSafe(v.substring(0, slash));
                    int from = v.indexOf("from ");
                    ratingCount = from > 0 ? parseIntSafe(v.substring(from + 5)) : 0;
                }
            } else if (line.startsWith("AI SUMMARY")) {
                aiUsed = line.contains("[AI-generated]");
                section = 1;
            } else if (line.startsWith("COACHING TIPS")) {
                section = 2;
            } else if (line.startsWith("COMPLETED ERRANDS")) {
                section = 3;
            } else if (line.startsWith("EARNINGS BY CATEGORY")
                    || line.startsWith("RATINGS RECEIVED")) {
                section = 0;
            } else if (section == 1 && !line.isEmpty()
                    && !line.startsWith("===") && narrative.isEmpty()) {
                narrative = line;
                section = 0;
            } else if (section == 2 && line.trim().length() > 3
                    && Character.isDigit(line.trim().charAt(0))
                    && line.trim().charAt(1) == '.') {
                tips = appendTip(tips, line.trim().substring(line.trim().indexOf(". ") + 2));
            } else if (section == 3 && line.startsWith("  ") && line.contains(" | ")) {
                // "  E001 | Cat | pickup -> dropoff | RM 5.00 | completed 2026-12-09 13:00"
                String body = line.trim();
                int p1 = body.indexOf(" | ");
                int p2 = body.indexOf(" | ", p1 + 1);
                int p3 = body.indexOf(" | ", p2 + 1);
                int p4 = body.indexOf(" | ", p3 + 1);
                if (p1 > 0 && p2 > p1 && p3 > p2 && p4 > p3) {
                    actIds[nAct] = body.substring(0, p1);
                    actCats[nAct] = body.substring(p1 + 3, p2);
                    actRoutes[nAct] = body.substring(p2 + 3, p3);
                    actAmounts[nAct] = body.substring(p3 + 3, p4);
                    actDone[nAct] = body.substring(p4 + 3).replaceFirst("^completed ", "");
                    nAct++;
                }
            }
        }
        if (narrative.isEmpty()) return null; // corrupt record: regenerate instead

        // weekEnd = weekStart + 6 days (always consistent with weekStart)
        String weekEnd;
        try {
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.setTime(FILE_DATE.parse(weekStart));
            c.add(java.util.Calendar.DATE, 6);
            weekEnd = FILE_DATE.format(c.getTime());
        } catch (ParseException e) {
            return null;
        }

        return new WeeklyReport(runnerId, runnerName, weekStart, weekEnd,
                true, true,
                earnings, pending, completed, avgRating, ratingCount, 0,
                new String[0], new double[0], new int[0],
                trim(actIds, nAct), trim(actCats, nAct), trim(actRoutes, nAct),
                trim(actAmounts, nAct), trim(actDone, nAct), nAct,
                new String[0], new String[0], 0,
                Double.NaN, -1, Double.NaN,
                narrative, tips, aiUsed, System.currentTimeMillis());
    }

    private String[] appendTip(String[] tips, String tip) {
        String[] out = new String[tips.length + 1];
        for (int t = 0; t < tips.length; t++) out[t] = tips[t];
        out[tips.length] = tip;
        return out;
    }

    /**
     * The reports store bridge (latest-report-per-runner, injected by the
     * facade). loadLatestRecord returns [0]=weekStart, [1]=signature,
     * [2..]=report txt lines, or null when the runner has no report.
     */
    public interface ReportStore {
        String[] loadLatestRecord(String runnerId);
        void saveReport(String runnerId, String weekStart, String signature,
                        String[] txtLines, long stamp);
    }

    // ---- AI ----

    /**
     * Builds the fact-sheet prompt (numbers are facts, not requests), asks
     * for compact JSON {"narrative":..., "tip1":..., "tip2":..., "tip3":...}
     * and returns {narrative, tip1..3} or null on any AI failure.
     */
    private String[] askAi(String runnerName, String start, String end, double earnings,
                           double pending, int completed, double avgRating, int ratingN,
                           String[] cats, double[] catAmounts, int[] catCounts, int nCats,
                           double prevEarnings) {
        StringBuilder facts = new StringBuilder();
        facts.append("Runner: ").append(runnerName).append('\n');
        facts.append("Week: ").append(start).append(" to ").append(end).append('\n');
        facts.append("Errands completed: ").append(completed).append('\n');
        facts.append("Earnings paid: RM ").append(String.format("%.2f", earnings)).append('\n');
        if (pending > 0) facts.append("Awaiting payment: RM ")
                .append(String.format("%.2f", pending)).append('\n');
        facts.append("Average rating: ").append(ratingN == 0 ? "no ratings yet"
                : String.format("%.1f", avgRating) + "/5 from " + ratingN + " ratings").append('\n');
        for (int i = 0; i < nCats; i++) {
            facts.append("Category: ").append(cats[i]).append(" - RM ")
                    .append(String.format("%.2f", catAmounts[i]))
                    .append(" from ").append(catCounts[i]).append(" errand(s)\n");
        }
        if (!Double.isNaN(prevEarnings)) {
            facts.append("Last week's paid earnings: RM ")
                    .append(String.format("%.2f", prevEarnings)).append('\n');
        }
        String prompt = "You are writing a weekly performance report for a university "
                + "campus errand runner. Use ONLY the facts below - never invent numbers, "
                + "errands or names.\n" + facts
                + "Write: (1) narrative: 3-4 encouraging sentences summarising the week, "
                + "mentioning concrete facts; (2) tip1/tip2/tip3: three short actionable "
                + "coaching tips (max 15 words each) grounded in the facts. "
                + "Reply with compact JSON only, exactly this shape: "
                + "{\"narrative\":\"...\",\"tip1\":\"...\",\"tip2\":\"...\",\"tip3\":\"...\"}";

        try {
            String reply = ai.ask(prompt);
            String narrative = JsonUtil.extractString(reply, "narrative");
            String t1 = JsonUtil.extractString(reply, "tip1");
            String t2 = JsonUtil.extractString(reply, "tip2");
            String t3 = JsonUtil.extractString(reply, "tip3");
            if (narrative == null || narrative.isEmpty()) return null;
            if (t1 == null || t1.isEmpty()) t1 = "Keep accepting errands that fit your schedule.";
            if (t2 == null || t2.isEmpty()) t2 = "Check the planner before accepting multi-stop days.";
            if (t3 == null || t3.isEmpty()) t3 = "Ask requesters to mark payments promptly.";
            return new String[] {narrative, t1, t2, t3};
        } catch (AIServiceException e) {
            return null; // offline mode: deterministic text stands in
        }
    }

    private String fallbackNarrative(String name, double earnings, int completed,
                                     double avgRating, String start, String end) {
        StringBuilder sb = new StringBuilder();
        sb.append("Weekly report for ").append(start).append(" to ").append(end).append(". ");
        if (completed == 0) {
            sb.append("No errands were completed this week. Browse open errands to get ");
            sb.append("your next job and start building this week's numbers.");
        } else {
            sb.append(name).append(" completed ").append(completed)
              .append(completed == 1 ? " errand" : " errands")
              .append(" this week");
            if (earnings > 0) {
                sb.append(" and earned ").append(WeeklyReport.money(earnings));
            }
            if (avgRating > 0) {
                sb.append(String.format(", holding an average rating of %.1f/5.", avgRating));
            } else {
                sb.append(".");
            }
        }
        sb.append(" [offline mode]");
        return sb.toString();
    }

    private String[] fallbackTips(int completed, double earnings) {
        String[] tips = new String[3];
        if (completed == 0) {
            tips[0] = "Browse open errands daily - early offers usually pay better.";
        } else if (earnings / completed >= 5.0) {
            tips[0] = "Your average pay per errand is strong - prioritise similar categories.";
        } else {
            tips[0] = "Look for errands with higher pay per trip to raise your weekly total.";
        }
        tips[1] = "Use Plan my day to cluster nearby drop-offs and save walking time.";
        tips[2] = "Complete errands before their deadlines to protect your rating.";
        return tips;
    }

    // ---- txt report (course-required file output) ----

    /**
     * Plain-text report layout. The first lines are parsed back by
     * loadReportStats (week-over-week), so keep their wording stable.
     */
    private String[] buildTxt(WeeklyReport r) {
        int cap = 30 + r.getActivityCount() * 2 + r.getCategoryCount()
                + r.getRatingEntries() + r.getTips().length;
        String[] lines = new String[cap];
        int i = 0;
        lines[i++] = "===============================================";
        lines[i++] = "  WEEKLY RUNNER REPORT - " + r.getRunnerName()
                + " (" + r.getRunnerId() + ")";
        lines[i++] = "  Week " + r.getWeekStart() + " to " + r.getWeekEnd()
                + (r.isRefreshed() ? "  [refreshed]" : "  [new]");
        lines[i++] = "===============================================";
        lines[i++] = "";
        lines[i++] = "SCORECARD";
        lines[i++] = "Earnings paid: " + WeeklyReport.money(r.getEarnings());
        lines[i++] = "Awaiting payment: " + WeeklyReport.money(r.getPendingAmount());
        lines[i++] = "Errands completed: " + r.getCompletedCount();
        lines[i++] = "Average rating: "
                + (r.getRatingCount() == 0 ? "no ratings yet"
                        : String.format("%.1f/5 from %d rating(s)",
                                r.getAvgRating(), r.getRatingCount()));
        if (!Double.isNaN(r.getPrevEarnings())) {
            lines[i++] = "Previous week earnings: " + WeeklyReport.money(r.getPrevEarnings());
        }
        if (r.getUndatedCount() > 0) {
            lines[i++] = "Note: " + r.getUndatedCount()
                    + " completed errand(s) predate completion timestamps and are not in this week.";
        }
        lines[i++] = "";
        lines[i++] = "AI SUMMARY" + (r.isAiUsed() ? " [AI-generated]" : " [offline mode]");
        lines[i++] = r.getNarrative();
        lines[i++] = "";
        lines[i++] = "COACHING TIPS" + (r.isAiUsed() ? " [AI-generated]" : " [offline mode]");
        for (int t = 0; t < r.getTips().length; t++) {
            lines[i++] = "  " + (t + 1) + ". " + r.getTips()[t];
        }
        lines[i++] = "";
        lines[i++] = "EARNINGS BY CATEGORY";
        for (int c = 0; c < r.getCategoryCount(); c++) {
            lines[i++] = "  " + pad(r.getCategories()[c], 24) + WeeklyReport.money(r.getCategoryAmounts()[c])
                    + "  (" + r.getCategoryCounts()[c] + " errand"
                    + (r.getCategoryCounts()[c] == 1 ? "" : "s") + ")";
        }
        if (r.getCategoryCount() == 0) lines[i++] = "  (none this week)";
        lines[i++] = "";
        lines[i++] = "COMPLETED ERRANDS (" + r.getActivityCount() + ")";
        for (int a = 0; a < r.getActivityCount(); a++) {
            lines[i++] = "  " + r.getActivityIds()[a] + " | " + r.getActivityCategories()[a]
                    + " | " + r.getActivityRoutes()[a]
                    + " | " + r.getActivityAmounts()[a]
                    + " | completed " + r.getActivityCompleted()[a];
        }
        if (r.getActivityCount() == 0) lines[i++] = "  (none this week)";
        lines[i++] = "";
        lines[i++] = "RATINGS RECEIVED (" + r.getRatingEntries() + ")";
        for (int t = 0; t < r.getRatingEntries(); t++) {
            lines[i++] = "  " + r.getRatingStars()[t] + " | " + r.getRatingComments()[t];
        }
        if (r.getRatingEntries() == 0) lines[i++] = "  (none this week)";
        lines[i++] = "";
        lines[i++] = "Generated " + COMPLETION_FORMAT.format(new Date(r.getGeneratedAt()))
                + " | Errand Hub weekly report";
        String[] out = new String[i];
        for (int k = 0; k < i; k++) out[k] = lines[k];
        return out;
    }

    // ---- HTML report (styled twin, fully offline) ----

    /**
     * Self-contained branded HTML: inline CSS, base64 avatar, SVG bar
     * chart (earnings by category) and an activity table. No external
     * fonts, images or scripts, so it renders identically anywhere.
     */
    private String buildHtml(WeeklyReport r) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n");
        sb.append("<title>Weekly Report - ").append(esc(r.getRunnerName())).append("</title>\n");
        sb.append("<style>\n");
        sb.append("body{margin:0;background:#f8fafc;color:#134e4a;"
                + "font-family:'Plus Jakarta Sans','Segoe UI',Arial,sans-serif;}\n");
        sb.append(".wrap{max-width:860px;margin:32px auto;padding:0 24px;}\n");
        sb.append(".hero{background:linear-gradient(135deg,#0d9488,#134e4a);color:#fff;"
                + "border-radius:16px;padding:32px;display:flex;justify-content:space-between;"
                + "align-items:center;}\n");
        sb.append(".hero h1{margin:0;font-size:26px;}\n");
        sb.append(".hero .week{opacity:.85;font-size:14px;margin-top:6px;}\n");
        sb.append(".badge{background:#ccfbf1;color:#134e4a;font-size:12px;font-weight:700;"
                + "padding:6px 12px;border-radius:999px;letter-spacing:.4px;}\n");
        sb.append(".avatar{width:72px;height:72px;border-radius:50%;object-fit:cover;"
                + "border:3px solid rgba(255,255,255,.6);background:#0f766e;}\n");
        sb.append(".cards{display:flex;gap:16px;margin-top:24px;flex-wrap:wrap;}\n");
        sb.append(".card{flex:1;min-width:150px;background:#fff;border:1px solid #e2e8f0;"
                + "border-radius:12px;padding:18px;box-shadow:0 1px 3px rgba(19,78,74,.08);}\n");
        sb.append(".card .label{font-size:12px;color:#64748b;text-transform:uppercase;"
                + "letter-spacing:.6px;}\n");
        sb.append(".card .value{font-size:24px;font-weight:800;margin-top:6px;}\n");
        sb.append(".card .delta{font-size:12px;margin-top:4px;}\n");
        sb.append(".delta.up{color:#0d9488;}.delta.down{color:#ea580c;}.delta.flat{color:#64748b;}\n");
        sb.append("section{background:#fff;border:1px solid #e2e8f0;border-radius:12px;"
                + "padding:24px;margin-top:24px;}\n");
        sb.append("h2{margin:0 0 12px;font-size:16px;letter-spacing:.3px;}\n");
        sb.append(".narrative{line-height:1.6;font-size:15px;}\n");
        sb.append(".tag{font-size:11px;font-weight:700;padding:3px 8px;border-radius:999px;"
                + "margin-left:8px;vertical-align:middle;}\n");
        sb.append(".tag.ai{background:#ccfbf1;color:#0f766e;}\n");
        sb.append(".tag.off{background:#f1f5f9;color:#64748b;}\n");
        sb.append(".tips{margin:0;padding-left:20px;}\n");
        sb.append(".tips li{margin:6px 0;line-height:1.5;}\n");
        sb.append("table{width:100%;border-collapse:collapse;font-size:14px;}\n");
        sb.append("th{text-align:left;color:#64748b;font-size:12px;text-transform:uppercase;"
                + "letter-spacing:.5px;padding:8px;border-bottom:1px solid #e2e8f0;}\n");
        sb.append("td{padding:10px 8px;border-bottom:1px solid #f1f5f9;}\n");
        sb.append("tr:last-child td{border-bottom:none;}\n");
        sb.append(".footer{color:#64748b;font-size:12px;text-align:center;margin:24px 0;}\n");
        sb.append("</style>\n</head>\n<body>\n<div class=\"wrap\">\n");

        // hero: name, week, refreshed/new badge, avatar
        sb.append("<div class=\"hero\"><div><h1>Weekly Report — ")
          .append(esc(r.getRunnerName())).append("</h1>");
        sb.append("<div class=\"week\">").append(esc(r.getWeekStart())).append(" → ")
          .append(esc(r.getWeekEnd()))
          .append(" · generated ").append(esc(COMPLETION_FORMAT.format(new Date(r.getGeneratedAt()))))
          .append("</div></div>");
        sb.append("<div style=\"text-align:right\"><span class=\"badge\">")
          .append(r.isRefreshed() ? "REFRESHED" : "NEW REPORT").append("</span><br>");
        String avatar = avatarImgHtml(r.getRunnerId());
        if (avatar != null) sb.append(avatar);
        sb.append("</div></div>\n");

        // scorecard cards
        sb.append("<div class=\"cards\">");
        sb.append(scoreCard("Earnings", WeeklyReport.money(r.getEarnings()),
                deltaText(r.getEarnings(), r.getPrevEarnings(), true)));
        sb.append(scoreCard("Errands completed", String.valueOf(r.getCompletedCount()),
                deltaIntText(r.getCompletedCount(), r.getPrevCompleted())));
        sb.append(scoreCard("Avg rating", r.getRatingCount() == 0 ? "—"
                        : String.format("%.1f/5", r.getAvgRating()),
                r.getRatingCount() + " rating" + (r.getRatingCount() == 1 ? "" : "s")));
        sb.append(scoreCard("Awaiting payment", WeeklyReport.money(r.getPendingAmount()),
                "completed, not yet paid"));
        sb.append("</div>\n");

        // narrative
        sb.append("<section><h2>AI Summary")
          .append(r.isAiUsed()
                  ? " <span class=\"tag ai\">AI-GENERATED</span>"
                  : " <span class=\"tag off\">OFFLINE MODE</span>")
          .append("</h2><p class=\"narrative\">").append(esc(r.getNarrative()))
          .append("</p></section>\n");

        // tips
        sb.append("<section><h2>Coaching tips</h2><ol class=\"tips\">");
        for (int t = 0; t < r.getTips().length; t++) {
            sb.append("<li>").append(esc(r.getTips()[t])).append("</li>");
        }
        sb.append("</ol></section>\n");

        // earnings by category: SVG bar chart
        if (r.getCategoryCount() > 0) {
            sb.append("<section><h2>Earnings by category</h2>");
            sb.append(buildCategoryChart(r));
            sb.append("</section>\n");
        }

        // activity table
        sb.append("<section><h2>Completed errands (").append(r.getActivityCount())
          .append(")</h2>");
        if (r.getActivityCount() == 0) {
            sb.append("<p class=\"narrative\">No errands were completed in this week.</p>");
        } else {
            sb.append("<table><tr><th>ID</th><th>Category</th><th>Route</th><th>Pay</th>"
                    + "<th>Completed</th></tr>");
            for (int a = 0; a < r.getActivityCount(); a++) {
                sb.append("<tr><td>").append(esc(r.getActivityIds()[a]))
                  .append("</td><td>").append(esc(r.getActivityCategories()[a]))
                  .append("</td><td>").append(esc(r.getActivityRoutes()[a]))
                  .append("</td><td>").append(esc(r.getActivityAmounts()[a]))
                  .append("</td><td>").append(esc(r.getActivityCompleted()[a]))
                  .append("</td></tr>");
            }
            sb.append("</table>");
        }
        sb.append("</section>\n");

        // ratings
        sb.append("<section><h2>Ratings received</h2>");
        if (r.getRatingEntries() == 0) {
            sb.append("<p class=\"narrative\">No ratings were received this week.</p>");
        } else {
            sb.append("<table><tr><th>Stars</th><th>Comment</th></tr>");
            for (int t = 0; t < r.getRatingEntries(); t++) {
                sb.append("<tr><td>").append(esc(r.getRatingStars()[t]))
                  .append("</td><td>").append(esc(r.getRatingComments()[t]))
                  .append("</td></tr>");
            }
            sb.append("</table>");
        }
        sb.append("</section>\n");

        if (r.getUndatedCount() > 0) {
            sb.append("<p class=\"footer\">").append(r.getUndatedCount())
              .append(" completed errand(s) predate completion timestamps and are not counted in any week.</p>");
        }
        sb.append("<p class=\"footer\">Errand Hub · weekly runner report · data synced via cloud</p>");
        sb.append("</div>\n</body>\n</html>\n");
        return sb.toString();
    }

    /** Inline SVG bar chart (no scripts/CDN): one bar per category. */
    private String buildCategoryChart(WeeklyReport r) {
        double max = 0.0;
        for (int c = 0; c < r.getCategoryCount(); c++) {
            if (r.getCategoryAmounts()[c] > max) max = r.getCategoryAmounts()[c];
        }
        if (max <= 0) max = 1.0;
        int width = 720;
        int barH = 30;
        int gap = 18;
        int labelW = 170;
        int height = r.getCategoryCount() * (barH + gap) + 10;
        StringBuilder svg = new StringBuilder();
        svg.append("<svg viewBox=\"0 0 ").append(width).append(' ').append(height)
           .append("\" width=\"100%\" role=\"img\" aria-label=\"Earnings by category\">");
        for (int c = 0; c < r.getCategoryCount(); c++) {
            int y = c * (barH + gap);
            int barW = (int) Math.round((width - labelW - 90)
                    * (r.getCategoryAmounts()[c] / max));
            if (barW < 2) barW = 2;
            svg.append("<text x=\"0\" y=\"").append(y + barH / 2 + 4)
               .append("\" font-size=\"13\" fill=\"#64748b\">")
               .append(esc(truncate(r.getCategories()[c], 24))).append("</text>");
            svg.append("<rect x=\"").append(labelW).append("\" y=\"").append(y)
               .append("\" width=\"").append(barW).append("\" height=\"").append(barH)
               .append("\" rx=\"6\" fill=\"#0d9488\"/>");
            svg.append("<text x=\"").append(labelW + barW + 8).append("\" y=\"")
               .append(y + barH / 2 + 4)
               .append("\" font-size=\"13\" font-weight=\"700\" fill=\"#134e4a\">RM ")
               .append(String.format("%.2f", r.getCategoryAmounts()[c])).append("</text>");
        }
        svg.append("</svg>");
        return svg.toString();
    }

    private String scoreCard(String label, String value, String delta) {
        String cls = delta.startsWith("▲") ? "up" : delta.startsWith("▼") ? "down" : "flat";
        return "<div class=\"card\"><div class=\"label\">" + esc(label)
                + "</div><div class=\"value\">" + esc(value)
                + "</div><div class=\"delta " + cls + "\">" + esc(delta) + "</div></div>";
    }

    private String deltaText(double now, double prev, boolean money) {
        if (Double.isNaN(prev)) return "no previous week";
        double diff = now - prev;
        if (money) {
            String d = WeeklyReport.money(Math.abs(diff));
            return diff > 0 ? "▲ " + d + " vs last week"
                    : diff < 0 ? "▼ " + d + " vs last week" : "same as last week";
        }
        return diff > 0 ? "▲" : diff < 0 ? "▼" : "—";
    }

    private String deltaIntText(int now, int prev) {
        if (prev < 0) return "no previous week";
        int diff = now - prev;
        return diff > 0 ? "▲ +" + diff + " vs last week"
                : diff < 0 ? "▼ " + diff + " vs last week" : "same as last week";
    }

    /** Base64 avatar <img> for the runner, or null when no photo exists. */
    private String avatarImgHtml(String runnerId) {
        User u = users.findById(runnerId);
        if (u == null || u.getPhotoPath() == null || u.getPhotoPath().isEmpty()) return null;
        String base64 = com.strawberryespresso.cloud.CloudSync.readAvatar(u.getPhotoPath());
        if (base64 == null) return null;
        return "<img class=\"avatar\" src=\"data:image/png;base64," + base64
                + "\" alt=\"avatar\">";
    }

    // ---- helpers ----

    private Date parseCompletedAt(String value) {
        if (value == null || value.isEmpty()) return null;
        try {
            return COMPLETION_FORMAT.parse(value.trim());
        } catch (ParseException e) {
            return null;
        }
    }

    private String[] trim(String[] src, int n) {
        String[] out = new String[n];
        for (int i = 0; i < n; i++) out[i] = src[i];
        return out;
    }

    private String pad(String s, int width) {
        StringBuilder sb = new StringBuilder(s == null ? "" : s);
        while (sb.length() < width) sb.append(' ');
        return sb.toString();
    }

    private String truncate(String s, int max) {
        if (s == null || s.length() <= max) return s;
        return s.substring(0, max - 1) + "…";
    }

    private String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '<') sb.append("&lt;");
            else if (c == '>') sb.append("&gt;");
            else if (c == '&') sb.append("&amp;");
            else if (c == '"') sb.append("&quot;");
            else sb.append(c);
        }
        return sb.toString();
    }

    private double parseRm(String s) {
        // "RM 12.50" or "12.50"
        String digits = s.trim();
        int sp = digits.lastIndexOf(' ');
        if (sp >= 0) digits = digits.substring(sp + 1);
        return parseDoubleSafe(digits);
    }

    private double parseDoubleSafe(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
