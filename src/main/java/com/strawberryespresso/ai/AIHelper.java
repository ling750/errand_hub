package com.strawberryespresso.ai;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/**
 * Single gateway for ALL AI requests.
 * Reads API key + endpoint + model from config.txt (key never in source or
 * GitHub), talks HTTP via HttpURLConnection, and builds/parses JSON with
 * String methods only (JsonUtil). Every reply is logged to ai_log.txt.
 * Throws AIServiceException on missing key, network failure, HTTP error or
 * malformed reply; callers catch it and keep the app working.
 */
public class AIHelper {

    private String apiKey;
    private String apiEndpoint;
    private String modelName;

    public AIHelper() throws AIServiceException {
        loadConfig();
    }

    private void loadConfig() throws AIServiceException {
        try (BufferedReader br = new BufferedReader(
                new FileReader(com.strawberryespresso.fileio.TextFileUtil.resolve("config.txt")))) {
            String line;
            while ((line = br.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq > 0) {
                    String key = line.substring(0, eq).trim();
                    String value = line.substring(eq + 1).trim();
                    if ("API_KEY".equals(key)) apiKey = value;
                    if ("API_ENDPOINT".equals(key)) apiEndpoint = value;
                    if ("MODEL".equals(key)) modelName = value;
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
        if (apiEndpoint == null || apiEndpoint.isEmpty()) {
            throw new AIServiceException("API_ENDPOINT missing in config.txt.");
        }
        if (modelName == null || modelName.isEmpty()) {
            modelName = "ilmu-mini-v3.3";
        }
    }

    /**
     * Sends a prompt to the AI service and returns the reply text.
     * The JSON request body and the reply parsing use String methods only.
     */
    public String ask(String prompt) throws AIServiceException {
        String body = buildRequestBody(prompt);

        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(apiEndpoint).toURL().openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(60000);
            conn.setDoOutput(true);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }

            int code = conn.getResponseCode();
            if (code != 200) {
                throw new AIServiceException(
                    "AI service returned HTTP " + code + ". Falling back to local logic.");
            }

            String response;
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                response = sb.toString();
            }

            String reply = parseReply(response);
            if (reply == null || reply.isEmpty()) {
                throw new AIServiceException("AI reply was empty or malformed. Falling back to local logic.");
            }

            logReply(prompt, reply);
            return reply;
        } catch (IOException e) {
            throw new AIServiceException(
                "Could not reach the AI service (network down or endpoint wrong). Falling back to local logic.", e);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** True when the AI service is usable; lets the facade degrade silently. */
    public boolean isAvailable() {
        return apiKey != null && !apiKey.isEmpty() && apiEndpoint != null && !apiEndpoint.isEmpty();
    }

    /** Builds the chat-completions request body with String concatenation only. */
    private String buildRequestBody(String prompt) {
        return "{"
            + "\"model\":\"" + JsonUtil.escape(modelName) + "\","
            + "\"temperature\":0.2,"
            + "\"messages\":["
            + "{\"role\":\"system\",\"content\":\""
            + "You are a campus errand assistant. Follow the requested output format exactly. "
            + "Reply with compact JSON only: no markdown fences, no commentary."
            + "\"},"
            + "{\"role\":\"user\",\"content\":\"" + JsonUtil.escape(prompt) + "\"}"
            + "]}";
    }

    /** Pulls choices[0].message.content out of the response via indexOf/substring. */
    private String parseReply(String response) {
        // strip optional markdown fences some models add despite instructions
        String json = response.trim();
        if (json.startsWith("```")) {
            int first = json.indexOf('\n');
            int last = json.lastIndexOf("```");
            if (first >= 0 && last > first) json = json.substring(first + 1, last).trim();
        }
        String content = JsonUtil.extractString(json, "content");
        if (content == null) return json; // already plain text
        if (content.startsWith("```")) {
            int first = content.indexOf('\n');
            int last = content.lastIndexOf("```");
            if (first >= 0 && last > first) content = content.substring(first + 1, last).trim();
        }
        return content;
    }

    /** Appends each AI reply to ai_log.txt. */
    private void logReply(String prompt, String reply) {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(
                com.strawberryespresso.fileio.TextFileUtil.resolve("ai_log.txt"), true))) {
            bw.write(LocalDateTime.now() + " | PROMPT: " + prompt.replace("\n", " "));
            bw.newLine();
            bw.write(LocalDateTime.now() + " | REPLY : " + reply.replace("\n", " "));
            bw.newLine();
            bw.write("----");
            bw.newLine();
        } catch (IOException e) {
            // logging must never take the app down with it
        }
    }
}
