import com.strawberryespresso.controller.*;
import com.strawberryespresso.model.*;

/**
 * Offline-verifiable checks for RouteService + travel-mode wiring.
 * Network legs are exercised live when reachable; the offline path is
 * forced by an unreachable ROUTE_ENDPOINT in a temp config. Run:
 *   javac -cp target/classes -d build-test RouteModeTest.java (src/test/java)
 *   java -cp target/classes;build-test RouteModeTest
 */
public class RouteModeTest {

    static int pass = 0, fail = 0;

    static void check(boolean ok, String what) {
        if (ok) { pass++; System.out.println("PASS " + what); }
        else    { fail++; System.out.println("FAIL " + what); }
    }

    public static void main(String[] args) throws Exception {

        // 1. modes surface + validation
        String[] modes = RouteService.getModes();
        check(modes.length == 3 && "Walking".equals(modes[0])
                && "Cycling".equals(modes[1]) && "Driving".equals(modes[2]),
                "modes are Walking/Cycling/Driving");
        check(RouteService.isKnownMode("cycling") && !RouteService.isKnownMode("Teleport"),
                "mode validation case-insensitive, unknown rejected");

        // 2. CampusMap helpers
        double[] kk11 = CampusMap.landmarkLatLon("KK11");
        check(kk11 != null && Math.abs(kk11[0] - 3.12946) < 0.001
                && Math.abs(kk11[1] - 101.66061) < 0.001,
                "landmarkLatLon returns KK11's documented real coordinate");
        check(CampusMap.landmarkLatLon("Nowhere") == null, "unknown landmark -> null");
        double straight = CampusMap.straightMetres("UM Central", "UM Post Office");
        check(straight > 100 && straight < 400, "straightMetres UMC->Post ~" + straight);

        // 3. facade mode state
        ErrandHubService hub = new ErrandHubService();
        check("Walking".equals(hub.getTravelMode()), "default mode is Walking");
        hub.setTravelMode("Cycling");
        check("Cycling".equals(hub.getTravelMode()), "setTravelMode Cycling");
        boolean threw = false;
        try { hub.setTravelMode("Jetpack"); }
        catch (com.strawberryespresso.exception.InvalidInputException ex) { threw = true; }
        check(threw, "setTravelMode rejects unknown mode with InvalidInputException");
        hub.setTravelMode("Walking");

        // 4. live OSRM measurement (skipped gracefully when offline)
        RouteService routes = new RouteService();
        double live = routes.travelMinutes("UM Central",
                "Faculty of Computer Science & Information Technology", "Walking");
        System.out.println("INFO live walking UM Central->FSKTM: " + live + " min");
        if (routes.isRouterUsed()) {
            check(live > 5 && live < 40, "live walk time plausible (measured route)");
        } else {
            check(live == CampusMap.walkingMinutes("UM Central",
                    "Faculty of Computer Science & Information Technology"),
                    "offline walk == calibrated formula");
        }
        double cycle = routes.travelMinutes("UM Central",
                "Faculty of Computer Science & Information Technology", "Cycling");
        double drive = routes.travelMinutes("UM Central",
                "Faculty of Computer Science & Information Technology", "Driving");
        System.out.println("INFO cycling " + cycle + " min, driving " + drive + " min");
        check(cycle < live && drive < cycle, "cycling faster than walking, driving fastest");

        // 5. cache file written with the measured pair
        String[] cache = com.strawberryespresso.fileio.TextFileUtil.readLines("data/walk_times.txt");
        boolean cachedPair = false;
        for (int i = 0; i < cache.length; i++) {
            if (cache[i].startsWith("UM Central|Faculty of Computer Science")) cachedPair = true;
        }
        check(cachedPair || !routes.isRouterUsed(),
                "measured pair cached in walk_times.txt (or offline)");

        // 6. reload: cache is read back and no new network call needed
        RouteService reloaded = new RouteService();
        double again = reloaded.travelMinutes("UM Central",
                "Faculty of Computer Science & Information Technology", "Walking");
        check(Math.abs(again - live) < 0.001, "cache reload returns the same minutes");

        // 7. unknown landmark contract
        check(routes.travelMinutes("UM Central", "Nowhere", "Cycling") == -1,
                "unknown landmark -> -1");

        System.out.println("\n" + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
