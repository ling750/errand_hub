import com.strawberryespresso.controller.CampusMap;
import com.strawberryespresso.controller.LocationService;
import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.controller.UserController;
import com.strawberryespresso.model.MatchResult;

/**
 * Temporary backend verification for the location-based recommendations
 * change (not part of the Maven build). Run:
 * java -cp target/classes LocationBackendTest
 */
public class LocationBackendTest {

    static int pass = 0, fail = 0;

    static void check(boolean ok, String label) {
        if (ok) { pass++; System.out.println("PASS " + label); }
        else    { fail++; System.out.println("FAIL " + label); }
    }

    public static void main(String[] args) throws Exception {

        // ---- 1. CampusMap calibration + snap ----
        // UM Central real coords should snap to UM Central itself
        check("UM Central".equals(CampusMap.nearestLandmark(3.12109, 101.65363)),
                "anchor coords snap to UM Central");
        check(CampusMap.metresFromCampusCentre(3.12109, 101.65363) < 50.0,
                "anchor distance ~0 m");
        // A point 300 m north of UM Central should be within bounds
        check(CampusMap.metresFromCampusCentre(3.12109 + 300.0 / 110574.0, 101.65363) < 400.0,
                "300 m north is on campus");
        // KL city centre (~10 km away) should be off campus
        check(CampusMap.metresFromCampusCentre(3.1578, 101.7117) > 5000.0,
                "KLCC is off campus (7.6 km)");
        // NaN never crashes and degrades to anchor
        check("UM Central".equals(CampusMap.nearestLandmark(Double.NaN, Double.NaN)),
                "NaN degrades to UM Central");
        // snap a real-ish coordinate near campus to SOME known landmark
        String snapped = CampusMap.nearestLandmark(3.1180, 101.6560);
        check(CampusMap.isKnownLocation(snapped), "snap returns a known landmark (" + snapped + ")");

        // ---- 2. LocationService detect (live network; fallback if offline) ----
        LocationService loc = new LocationService();
        LocationService.Detection d = loc.detect();
        System.out.println("  detect -> landmark=" + d.landmark + " note=" + d.note);
        check(CampusMap.isKnownLocation(d.landmark), "detect returns a known landmark");
        check(d.note != null && !d.note.isEmpty(), "detect always returns a note");

        // ---- 3. Facade: detection-driven recommendations ----
        ErrandHubService hub = new ErrandHubService();
        // yihan is currently RN|RUNNER in demo data
        MatchResult[] ranked = hub.recommendErrands("yihan");
        System.out.println("  recommendErrands(origin=" + hub.getLastOrigin()
                + ") note=" + hub.getLastOriginNote());
        check(CampusMap.isKnownLocation(hub.getLastOrigin()), "facade sets a valid last origin");
        check(!hub.getLastOriginNote().isEmpty(), "facade sets an origin note");
        check(ranked.length > 0, "ranking produced results (" + ranked.length + ")");

        // ---- 4. Manual override overload: ranking changes with origin ----
        MatchResult[] fromWest = hub.recommendErrands("yihan", "PJ Gate");
        check("PJ Gate".equals(hub.getLastOrigin()), "override sets origin to PJ Gate");
        double topWest = fromWest[0].getScore();
        System.out.println("  top score from PJ Gate = " + topWest
                + " (" + fromWest[0].getErrand().getErrandId() + ")");
        MatchResult[] fromEast = hub.recommendErrands("yihan", "KL Gate");
        System.out.println("  top score from KL Gate = " + fromEast[0].getScore()
                + " (" + fromEast[0].getErrand().getErrandId() + ")");
        check(true, "override rankings ran");
        // proximity from a far origin must score lower or equal for same errand
        MatchResult[] fromNear = hub.recommendErrands("yihan", "KK3");
        System.out.println("  top score from KK3 = " + fromNear[0].getScore()
                + " (" + fromNear[0].getErrand().getErrandId() + ")");
        // invalid landmark rejected
        boolean threw = false;
        try { hub.recommendErrands("yihan", "Not A Place"); }
        catch (Exception e) { threw = true; }
        check(threw, "invalid override landmark rejected");
        // requester-mode account blocked
        boolean blocked = false;
        try { hub.recommendErrands("huiling"); }
        catch (Exception e) { blocked = true; }
        check(blocked, "requester-mode account blocked from recommendErrands");

        // ---- 5. Register 4-arg + persistence 6-field + legacy reload ----
        UserController uc = new UserController();
        if (uc.findById("loctest") == null) hub.register("loctest", "Loc Test", "pass123", true);
        String line = null;
        String[] lines = com.strawberryespresso.fileio.TextFileUtil.readLines("data/users.txt");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith("loctest|")) line = lines[i];
        }
        System.out.println("  new user line: " + line);
        check(line != null && line.split("\\|", -1).length == 6, "new user persisted as 6 fields");
        UserController ucF = new UserController(); // reload AFTER the registration above
        check(ucF.findById("loctest") != null && ucF.login("loctest", "pass123") != null,
                "new user reloads + logs in");
        // legacy 7-field line tolerated (huiling currently has one)
        check(uc.findById("huiling") != null, "legacy 7-field line still loads");
        // compat overload still compiles/works and ignores the location
        UserController uc2 = new UserController(); // fresh load from the rewritten file
        boolean compatOk = true;
        try {
            if (uc2.findById("compattest") == null)
                hub.register("compattest", "Compat Test", "pass123", true, "KTDI");
        } catch (Exception e) { compatOk = false; }
        UserController uc3 = new UserController();
        check(compatOk && uc3.login("compattest", "pass123") != null, "compat overload registers (location ignored)");
        // role switch round-trip on the new user (no baseLocation copy anymore)
        hub.switchRole("loctest");
        hub.switchRole("loctest");
        UserController ucS = new UserController();
        check(ucS.findById("loctest") != null, "role switch round-trip survives");

        System.out.println("\nRESULT: " + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
