import com.strawberryespresso.ai.AIHelper;
import com.strawberryespresso.controller.*;
import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.*;

import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Report 2.0 verification (run with java -cp target/classes, NOT in Maven).
 * Exercises: signature short-circuit (zero AI re-calls), one record per
 * runner, file-pair overwrite, view-latest parse round-trip, legacy
 * normalization of the old 4-field / stale-signature formats.
 */
public class ReportV2Test {

    static int pass = 0;
    static int fail = 0;

    static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
        if (ok) pass++; else fail++;
    }

    public static void main(String[] args) throws Exception {
        // use a real AIHelper if config allows; offline works too (fallback text)
        AIHelper ai = null;
        try { ai = new AIHelper(); } catch (Exception e) { /* offline */ }
        System.out.println("AI online: " + (ai != null));

        ErrandController errands = new ErrandController();
        PaymentController payments = new PaymentController();
        RatingController ratings = new RatingController();
        UserController users = new UserController();
        ReportStoreController store = new ReportStoreController();
        ReportService.ReportStore bridge = new ReportService.ReportStore() {
            public String[] loadLatestRecord(String runnerId) {
                return store.loadLatestRecord(runnerId);
            }
            public void saveReport(String runnerId, String weekStart, String signature,
                                   String[] txtLines, long stamp) {
                store.saveReport(runnerId, weekStart, signature, txtLines, stamp);
            }
        };
        ReportService service = new ReportService(ai, errands, payments, ratings, users, bridge);

        // snapshot original data files (restore at the end)
        String origErrands = Files.readString(Paths.get(TextFileUtil.resolve("data/errands.txt")));
        String origPayments = Files.readString(Paths.get(TextFileUtil.resolve("data/payments.txt")));
        String origRatings = Files.readString(Paths.get(TextFileUtil.resolve("data/ratings.txt")));
        String origReportsTxt = Files.readString(Paths.get(TextFileUtil.resolve("data/reports.txt")));
        String origAiLog = aiLog();

        // pick or create a test runner
        User r = users.findById("repv2run");
        if (r == null) {
            users.register("repv2run", "Report V2 Runner", "pw123", true);
            r = users.findById("repv2run");
        }
        final String runnerId = r.getUserId();
        final String runnerName = r.getName();

        try {
            // ---- 1. first generation ----
            WeeklyReport first = service.generateWeeklyReport(runnerId, runnerName);
            check("first generation returns a report", first != null);
            check("first generation is not marked unchanged", !first.isUnchanged());
            check("store holds exactly ONE record for the runner",
                    countRunnerRecords(runnerId) == 1);

            // ---- 2. regenerate with unchanged data: zero AI, same report ----
            int aiLinesBefore = aiLogLines();
            long storeLenBefore = Files.size(Paths.get(TextFileUtil.resolve("data/reports.txt")));
            WeeklyReport second = service.generateWeeklyReport(runnerId, runnerName);
            int aiLinesAfter = aiLogLines();
            check("unchanged regeneration marked unchanged", second.isUnchanged());
            check("unchanged regeneration made ZERO AI calls",
                    aiLinesBefore == aiLinesAfter || ai == null);
            check("unchanged regeneration keeps ONE record",
                    countRunnerRecords(runnerId) == 1);
            check("store file not rewritten on unchanged path",
                    Files.size(Paths.get(TextFileUtil.resolve("data/reports.txt"))) == storeLenBefore);
            check("unchanged narrative preserved from stored report",
                    second.getNarrative().equals(first.getNarrative()));

            // ---- 3. view-latest parse round-trip ----
            WeeklyReport viewed = service.viewStoredReport(runnerId, runnerName,
                    store.loadLatestRecord(runnerId));
            check("view-latest parses stored record", viewed != null);
            check("view-latest marked unchanged", viewed.isUnchanged());
            check("view-latest scorecard matches stored earnings",
                    money(viewed.getEarnings()).equals(money(first.getEarnings())));
            check("view-latest activity rows parsed", viewed.getActivityCount()
                    == first.getActivityCount());
            check("view-latest tips parsed (3)", viewed.getTips().length == 3);

            // ---- 4. changed data: completes an errand in this week -> overwrite ----
            String now = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm")
                    .format(new java.util.Date());
            errands.create("repv2req", "Food pickup", "ReportV2 test errand",
                    "UM Central", "KK5", "2026-12-20 18:00", 7.50, false);
            Errand e = errands.findOpen()[0];
            errands.assignRunner(e.getErrandId(), runnerId);
            errands.completeErrand(e.getErrandId(), runnerId); // Accepted -> Completed, stamps completedAt
            payments.record(e.getErrandId(), "repv2req", runnerId, 7.50);
            payments.markPaid(e.getErrandId());
            ratings.add(e.getErrandId(), runnerId, 5, "fast");

            WeeklyReport third = service.generateWeeklyReport(runnerId, runnerName);
            check("changed data regenerates (not unchanged)", !third.isUnchanged());
            check("changed data marked refreshed", third.isRefreshed());
            check("still exactly ONE record after overwrite",
                    countRunnerRecords(runnerId) == 1);
            check("earnings include the new paid errand",
                    third.getEarnings() >= 7.50);
            check("file pair exists for the new week",
                    Files.exists(Paths.get(TextFileUtil.resolve(
                            "reports/report_" + runnerId + "_" + third.getWeekStart() + ".txt"))));

            // unchanged again after the changed-data report (idempotent)
            String[] recNow = store.loadLatestRecord(runnerId);
            System.out.println("  DEBUG stored sig: " + recNow[1]);
            WeeklyReport fourth = service.generateWeeklyReport(runnerId, runnerName);
            System.out.println("  DEBUG fourth unchanged=" + fourth.isUnchanged()
                    + " refreshed=" + fourth.isRefreshed());
            check("post-change regeneration is unchanged", fourth.isUnchanged());
            check("unchanged narrative equals regenerated narrative",
                    fourth.getNarrative().equals(third.getNarrative()));

            // ---- 5. legacy normalization: old 4-field + stale-signature lines ----
            String legacy = "oldrunner|2026-11-29|1700000000000|=== body line one ~ line two\n"
                    + "oldrunner2|2026-12-06|1796792346882|w=2026-12-06;e=0.00;p=0.00;c=0;r=-;n=0|=== stale sig body~row2\n"
                    + "oldrunner|2026-11-22|1600000000000|=== older week must lose\n";
            Files.write(Paths.get(TextFileUtil.resolve("data/reports.txt")),
                    legacy.getBytes("UTF-8"));
            ReportStoreController legacyStore = new ReportStoreController();
            check("legacy: one record per runner after load (normalized in memory)",
                    legacyStore.getReportCount() == 2);
            check("legacy: newest week kept for duplicated runner",
                    "2026-11-29".equals(legacyStore.latestWeek("oldrunner")));
            check("legacy: stale-signature record loads",
                    "2026-12-06".equals(legacyStore.latestWeek("oldrunner2")));
            String[] rec = legacyStore.loadLatestRecord("oldrunner2");
            check("legacy: body after signature field parses",
                    rec != null && rec.length > 2 && rec[2].startsWith("==="));
            String[] recOld = legacyStore.loadLatestRecord("oldrunner");
            check("legacy: 4-field (no signature) body parses",
                    recOld != null && recOld.length > 2 && recOld[2].startsWith("==="));

            // ---- 6. offline-AI fallback path still works ----
            ReportStoreController offlineStore = new ReportStoreController();
            ReportService offline = new ReportService(null, errands, payments, ratings, users,
                    new ReportService.ReportStore() {
                        public String[] loadLatestRecord(String runnerId) {
                            return offlineStore.loadLatestRecord(runnerId);
                        }
                        public void saveReport(String runnerId, String weekStart, String signature,
                                               String[] txtLines, long stamp) {
                            offlineStore.saveReport(runnerId, weekStart, signature, txtLines, stamp);
                        }
                    });
            WeeklyReport off = offline.generateWeeklyReport(runnerId, runnerName);
            check("offline service works", off != null);
        } finally {
            // ---- restore original data ----
            Files.write(Paths.get(TextFileUtil.resolve("data/errands.txt")),
                    origErrands.getBytes("UTF-8"));
            Files.write(Paths.get(TextFileUtil.resolve("data/payments.txt")),
                    origPayments.getBytes("UTF-8"));
            Files.write(Paths.get(TextFileUtil.resolve("data/ratings.txt")),
                    origRatings.getBytes("UTF-8"));
            Files.write(Paths.get(TextFileUtil.resolve("data/reports.txt")),
                    origReportsTxt.getBytes("UTF-8"));
            // remove test report files + test user's cloud push leftovers
            deleteReportsFor("repv2run");
            removeUserRow(origReportsTxt == null ? "" : null);
            System.out.println("data restored");
        }

        System.out.println();
        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }

    static String money(double d) { return WeeklyReport.money(d); }

    static String aiLog() {
        try {
            return Files.readString(Paths.get(TextFileUtil.resolve("ai_log.txt")));
        } catch (Exception e) {
            return "";
        }
    }

    static int aiLogLines() {
        String s = aiLog();
        return s.isEmpty() ? 0 : s.split("\n").length;
    }

    /** Number of reports.txt lines whose first field is the runner. */
    static int countRunnerRecords(String runnerId) {
        try {
            String[] lines = TextFileUtil.readLines("data/reports.txt");
            int n = 0;
            for (String line : lines) {
                if (line.trim().isEmpty()) continue;
                String f = line.split("\\|", 2)[0];
                if (f.equals(runnerId)) n++;
            }
            return n;
        } catch (Exception e) {
            return -1;
        }
    }

    static int countRecordsIn(ReportStoreController store, String runnerId) {
        try {
            String[] lines = TextFileUtil.readLines("data/reports.txt");
            int n = 0;
            for (String line : lines) {
                if (line.trim().isEmpty()) continue;
                if (line.split("\\|", 2)[0].equals(runnerId)) n++;
            }
            return n;
        } catch (Exception e) {
            return -1;
        }
    }

    static void deleteReportsFor(String runnerId) {
        String[] lines = TextFileUtil.readLines("data/reports.txt");
        java.util.List<String> keep = new java.util.ArrayList<>(); // test-only, not app code
        for (String line : lines) {
            if (!line.trim().isEmpty() && !line.split("\\|", 2)[0].equals(runnerId)) {
                keep.add(line);
            }
        }
        try {
            Files.write(Paths.get(TextFileUtil.resolve("data/reports.txt")),
                    String.join("\n", keep).getBytes("UTF-8"));
        } catch (Exception ignored) { }
    }

    static void removeUserRow(String ignored) {
        // repv2run user row: remove from users.txt via simple filter
        try {
            String[] lines = TextFileUtil.readLines("data/users.txt");
            java.util.List<String> keep = new java.util.ArrayList<>();
            for (String line : lines) {
                if (!line.trim().isEmpty() && !line.split("\\|", 2)[0].equals("repv2run")) {
                    keep.add(line);
                }
            }
            Files.write(Paths.get(TextFileUtil.resolve("data/users.txt")),
                    String.join("\n", keep).getBytes("UTF-8"));
        } catch (Exception e) { }
    }
}
