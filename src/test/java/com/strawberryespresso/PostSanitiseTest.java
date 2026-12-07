package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.InvalidInputException;

import java.util.ArrayList;
import java.util.List;

/**
 * Posts an errand with a multi-line description via the facade and
 * verifies errands.txt got a single sanitised line (the GUI submit
 * collapses whitespace before calling createErrand; this checks the
 * persistence shape of exactly that input). Removes the probe row
 * afterwards so demo data stays untouched.
 */
public class PostSanitiseTest {
    public static void main(String[] args) throws Exception {
        ErrandHubService hub = new ErrandHubService();
        // simulate exactly what the GUI submit now sends
        String desc = "line1\nline2   with   extra spaces".trim().replaceAll("\\s+", " ");
        try {
            hub.createErrand("huiling", "Probe cat", desc, "KTDI", "DTC",
                    "2030-12-30 12:00", 3.0, false);
        } catch (InvalidInputException | BusinessRuleException e) {
            System.out.println("FAIL post failed: " + e.getMessage());
            System.exit(1);
        }
        List<String> lines = java.nio.file.Files.readAllLines(
                java.nio.file.Path.of("data/errands.txt"));
        for (String line : lines) {
            if (line.contains("Probe cat")) {
                String savedDesc = line.split("\\|")[4];
                boolean ok = "line1 line2 with extra spaces".equals(savedDesc);
                System.out.println((ok ? "PASS " : "FAIL ")
                        + "desc sanitised: '" + savedDesc + "'");
                List<String> kept = new ArrayList<>();
                for (String l : lines) {
                    if (!l.contains("Probe cat")) {
                        kept.add(l);
                    }
                }
                java.nio.file.Files.write(java.nio.file.Path.of("data/errands.txt"), kept);
                System.out.println("PASS probe row removed");
                System.exit(ok ? 0 : 1);
            }
        }
        System.out.println("FAIL probe row not found");
        System.exit(1);
    }
}
