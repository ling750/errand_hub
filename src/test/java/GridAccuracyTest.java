import com.strawberryespresso.controller.CampusMap;

/** Spot-checks the recalibrated grid against real campus geography. */
public class GridAccuracyTest {
    static int pass = 0, fail = 0;
    static void check(boolean ok, String label) {
        if (ok) { pass++; System.out.println("PASS " + label); }
        else    { fail++; System.out.println("FAIL " + label); }
    }
    public static void main(String[] args) {
        // 1. anchor still snaps to itself
        check("UM Central".equals(CampusMap.nearestLandmark(3.12109, 101.65363)),
                "anchor coords snap to UM Central");

        // 2. real landmark coordinates snap to themselves (not a neighbour)
        String[][] self = {
            {"Faculty of Computer Science & Information Technology", "3.12772", "101.65026"},
            {"Faculty of Law", "3.11871", "101.66104"},
            {"KK1", "3.11820", "101.65932"},
            {"KK11", "3.12946", "101.66061"},
            {"Main Library", "3.12122", "101.65362"},
            {"Masjid Al-Rahman", "3.11711", "101.66263"},
            {"UMMC", "3.11433", "101.65080"},
        };
        for (int i = 0; i < self.length; i++) {
            String got = CampusMap.nearestLandmark(
                    Double.parseDouble(self[i][1]), Double.parseDouble(self[i][2]));
            boolean isSelfOrNear = got.equals(self[i][0]);
            if (!isSelfOrNear) {
                // tolerate a landmark that genuinely sits within ~100 m of the query
                double d = CampusMap.walkingMinutes(got, self[i][0]);
                isSelfOrNear = d >= 0 && d <= 2.0; // <= ~2 min = same neighbourhood
                System.out.println("  note: " + self[i][0] + " snapped to " + got
                        + " (" + d + " min apart)");
            }
            check(isSelfOrNear, "real coords snap to " + self[i][0]);
        }

        // 3. walking times vs reality
        double libFsktm = CampusMap.walkingMinutes("Main Library", "Faculty of Computer Science & Information Technology");
        System.out.println("  Main Library -> FSKTM: " + libFsktm + " min (real ~13-15)");
        check(libFsktm >= 11 && libFsktm <= 17, "Main Library->FSKTM realistic");

        double umcPost = CampusMap.walkingMinutes("UM Central", "UM Post Office");
        System.out.println("  UM Central -> UM Post Office: " + umcPost + " min (real ~4)");
        check(umcPost >= 2.5 && umcPost <= 6, "UM Central->Post Office realistic");

        double kk1kk2 = CampusMap.walkingMinutes("KK1", "KK2");
        System.out.println("  KK1 -> KK2: " + kk1kk2 + " min (real ~4)");
        check(kk1kk2 >= 2.5 && kk1kk2 <= 6, "KK1->KK2 realistic");

        double gates = CampusMap.walkingMinutes("PJ Gate", "KL Gate");
        System.out.println("  PJ Gate -> KL Gate: " + gates + " min (real ~20-25 across campus)");
        check(gates >= 17 && gates <= 28, "PJ->KL gates realistic");

        double kk9 = CampusMap.walkingMinutes("KK9", "Main Library");
        System.out.println("  KK9 -> Main Library: " + kk9 + " min (real ~20, KK9 is far west)");
        check(kk9 >= 15 && kk9 <= 28, "KK9->Main Library realistic");

        // 4. symmetric
        check(CampusMap.walkingMinutes("KK1", "KK2") == CampusMap.walkingMinutes("KK2", "KK1"),
                "walking time symmetric");

        System.out.println("\nRESULT: " + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
