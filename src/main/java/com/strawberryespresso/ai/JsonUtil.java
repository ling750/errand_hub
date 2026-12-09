package com.strawberryespresso.ai;

/**
 * Minimal JSON helpers built with String methods only (indexOf/substring).
 * Course rule: no external JSON libraries and no java.util collections.
 * Escaping is limited to the characters this app itself puts into JSON —
 * backslash, double quote, newline and carriage return.
 */
public final class JsonUtil {

    private JsonUtil() {
        // static utility, never instantiated
    }

    /** Escapes a value so it is safe to place inside a JSON string literal. */
    public static String escape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') sb.append("\\\\");
            else if (c == '"') sb.append("\\\"");
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else sb.append(c);
        }
        return sb.toString();
    }

    /**
     * Extracts the string value of a JSON property, e.g.
     * extractString({"a":"hi"},"a") -> "hi". Returns null if absent.
     */
    public static String extractString(String json, String property) {
        int idx = findValueStart(json, property);
        if (idx < 0 || json.charAt(idx) != '"') return null;
        int end = idx + 1;
        while (end < json.length()) {
            if (json.charAt(end) == '\\') end += 2; // skip escaped char
            else if (json.charAt(end) == '"') break;
            else end++;
        }
        if (end >= json.length()) return null;
        return unescape(json.substring(idx + 1, end));
    }

    /** Extracts a numeric property value, e.g. extractDouble(json,"score"). */
    public static double extractDouble(String json, String property) {
        int idx = findValueStart(json, property);
        if (idx < 0) return Double.NaN;
        int end = idx;
        while (end < json.length() && "+-0123456789.eE".indexOf(json.charAt(end)) >= 0) {
            end++;
        }
        try {
            return Double.parseDouble(json.substring(idx, end));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /**
     * Extracts a flat string array property, e.g.
     * extractStringArray({"order":["A","B"]},"order") -> {"A","B"}.
     * Only flat arrays of strings are needed by this app.
     */
    public static String[] extractStringArray(String json, String property) {
        int idx = findValueStart(json, property);
        if (idx < 0 || json.charAt(idx) != '[') return new String[0];
        int end = json.indexOf(']', idx);
        if (end < 0) return new String[0];
        String body = json.substring(idx + 1, end).trim();

        String[] temp = new String[100];
        int n = 0;
        int i = 0;
        while (i < body.length() && n < temp.length) {
            char c = body.charAt(i);
            if (c == '"') {
                int close = i + 1;
                while (close < body.length()) {
                    if (body.charAt(close) == '\\') close += 2;
                    else if (body.charAt(close) == '"') break;
                    else close++;
                }
                if (close >= body.length()) break;
                temp[n++] = unescape(body.substring(i + 1, close));
                i = close + 1;
            } else {
                i++;
            }
        }
        String[] result = new String[n];
        for (int k = 0; k < n; k++) result[k] = temp[k];
        return result;
    }

    /** Extracts a whole-number property value (timestamps), 0 if absent/bad. */
    public static long extractLong(String json, String property) {
        int idx = findValueStart(json, property);
        if (idx < 0) return 0;
        int end = idx;
        while (end < json.length() && "+-0123456789".indexOf(json.charAt(end)) >= 0) {
            end++;
        }
        try {
            return Long.parseLong(json.substring(idx, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Splits a JSON object into its top-level property snippets, e.g.
     * splitObject("{\"u1\":{...},\"u2\":{...}}") -> {"\"u1\":{...}", "\"u2\":{...}"}.
     * Tracks nested braces and string literals so record bodies containing
     * braces/commas stay intact. Used by CloudSync to read the RTDB dump.
     */
    public static String[] splitObject(String json) {
        String body = json.trim();
        if (body.startsWith("{")) body = body.substring(1);
        if (body.endsWith("}")) body = body.substring(0, body.length() - 1);

        String[] temp = new String[400];
        int n = 0;
        int depth = 0;
        boolean inString = false;
        int start = 0;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (inString) {
                if (c == '\\') i++; // skip escaped char
                else if (c == '"') inString = false;
            } else if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
            } else if (c == ',' && depth == 0) {
                if (n < temp.length) temp[n++] = body.substring(start, i);
                start = i + 1;
            }
        }
        if (start < body.length() && n < temp.length) temp[n++] = body.substring(start);
        String[] result = new String[n];
        for (int k = 0; k < n; k++) result[k] = temp[k];
        return result;
    }

    /** Locates the first character of a property's value (after the colon). */
    private static int findValueStart(String json, String property) {
        String needle = "\"" + property + "\"";
        int keyIdx = json.indexOf(needle);
        if (keyIdx < 0) return -1;
        int colon = json.indexOf(':', keyIdx + needle.length());
        if (colon < 0) return -1;
        int idx = colon + 1;
        while (idx < json.length() && json.charAt(idx) == ' ') idx++;
        return idx < json.length() ? idx : -1;
    }

    private static String unescape(String s) {
        return s.replace("\\n", "\n").replace("\\r", "\r")
                .replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
