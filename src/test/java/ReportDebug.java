import com.strawberryespresso.ai.AIHelper;
import com.strawberryespresso.controller.*;
import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.*;
import java.nio.file.Files;

public class ReportDebug {
    public static void main(String[] args) throws Exception {
        AIHelper ai = null;
        try { ai = new AIHelper(); } catch (Exception e) { }
        ErrandController errands = new ErrandController();
        PaymentController payments = new PaymentController();
        RatingController ratings = new RatingController();
        UserController users = new UserController();
        ReportStoreController store = new ReportStoreController();
        ReportService.ReportStore bridge = new ReportService.ReportStore() {
            public String[] loadLatestRecord(String id) { return store.loadLatestRecord(id); }
            public void saveReport(String id, String w, String sig, String[] lines, long st) {
                store.saveReport(id, w, sig, lines, st);
            }
        };
        ReportService service = new ReportService(ai, errands, payments, ratings, users, bridge);

        String orig = Files.readString(java.nio.file.Paths.get(TextFileUtil.resolve("data/reports.txt")));
        try {
            WeeklyReport r = service.generateWeeklyReport("repdbg", "Debug Runner");
            String[] rec = store.loadLatestRecord("repdbg");
            System.out.println("stored week=" + rec[0]);
            System.out.println("stored sig=" + rec[1]);
            WeeklyReport v = service.viewStoredReport("repdbg", "Debug Runner", rec);
            System.out.println("viewed=" + (v == null ? "NULL" : "ok, narrative=" + v.getNarrative()));
            if (v == null) {
                for (int i = 0; i < Math.min(rec.length, 25); i++) {
                    System.out.println("  line[" + i + "]: " + rec[i]);
                }
            }
        } finally {
            Files.write(java.nio.file.Paths.get(TextFileUtil.resolve("data/reports.txt")), orig.getBytes("UTF-8"));
        }
    }
}
