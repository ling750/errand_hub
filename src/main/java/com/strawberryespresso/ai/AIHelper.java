package com.strawberryespresso.ai;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.LocalDateTime;

/**
 * Single gateway for ALL AI requests (course requirement).
 * - Reads API key + endpoint from config.txt (key never in source/GitHub).
 * - HTTP via HttpURLConnection only.
 * - JSON built/parsed with String methods only (Phase 3).
 * - Every reply shown to a user is logged to ai_log.txt.
 * - Throws AIServiceException when the key/internet is unavailable.
 */
public class AIHelper {

    private String apiKey;
    private String apiEndpoint;

    public AIHelper() throws AIServiceException {
        loadConfig();
    }

    private void loadConfig() throws AIServiceException {
        try (BufferedReader br = new BufferedReader(new FileReader("config.txt"))) {
            String line;
            while ((line = br.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq > 0) {
                    String key = line.substring(0, eq).trim();
                    String value = line.substring(eq + 1).trim();
                    if ("API_KEY".equals(key)) apiKey = value;
                    if ("API_ENDPOINT".equals(key)) apiEndpoint = value;
                }
            }
        } catch (IOException e) {
            throw new AIServiceException(
                "config.txt not found or unreadable. AI features disabled; the app will use fallback mode.", e);
        }
        if (apiKey == null || apiKey.isEmpty() || apiKey.equals("YOUR_API_KEY_HERE")) {
            throw new AIServiceException(
                "No API key configured in config.txt. AI features disabled; the app will use fallback mode.");
        }
    }

    /** Sends a prompt to the AI service and returns the reply text. Logs every reply. */
    public String ask(String prompt) throws AIServiceException {
        if (apiEndpoint == null || apiEndpoint.isEmpty()) {
            throw new AIServiceException("API_ENDPOINT missing in config.txt.");
        }

        String reply;
        try {
            // Phase 3: build JSON body with String methods, call HttpURLConnection,
            // parse the reply with indexOf/substring. Placeholder for now.
            reply = "[AI placeholder] " + prompt;
        } catch (Exception e) {
            throw new AIServiceException("AI request failed. Falling back to local logic.", e);
        }

        logReply(prompt, reply);
        return reply;
    }

    /** Appends each AI reply shown to a user to ai_log.txt (course requirement). */
    private void logReply(String prompt, String reply) {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter("ai_log.txt", true))) {
            bw.write(LocalDateTime.now() + " | PROMPT: " + prompt.replace("\n", " "));
            bw.newLine();
            bw.write(LocalDateTime.now() + " | REPLY : " + reply.replace("\n", " "));
            bw.newLine();
            bw.write("----");
            bw.newLine();
        } catch (IOException e) {
            // Logging must never crash the app.
        }
    }
}
