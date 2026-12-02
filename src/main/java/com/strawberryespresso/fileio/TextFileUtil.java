package com.strawberryespresso.fileio;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Shared .txt reading/writing helpers. All persistence goes through
 * plain text files with a documented format (course requirement).
 */
public final class TextFileUtil {

    private TextFileUtil() {
    }

    /** Reads the whole file; returns String[0] if the file does not exist yet. */
    public static String[] readLines(String path) {
        java.io.File f = new java.io.File(path);
        if (!f.exists()) return new String[0];

        int count = 0;
        String[] lines = new String[500];
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (count >= lines.length) break; // cap for MVP data sizes
                lines[count++] = line;
            }
        } catch (IOException e) {
            System.out.println("Warning: could not read " + path + " - " + e.getMessage());
            return new String[0];
        }
        String[] result = new String[count];
        for (int i = 0; i < count; i++) result[i] = lines[i];
        return result;
    }

    /** Writes all lines to the file (overwrite = full save of that store). */
    public static void writeLines(String path, String[] lines) {
        java.io.File f = new java.io.File(path);
        java.io.File parent = f.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs(); // create data/ or reports/ on first save
        }
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(f))) {
            for (int i = 0; i < lines.length; i++) {
                bw.write(lines[i]);
                bw.newLine();
            }
        } catch (IOException e) {
            System.out.println("Warning: could not write " + path + " - " + e.getMessage());
        }
    }

    /**
     * Splits one line into fields using the '|' separator.
     * Empty fields are preserved so indexes stay stable.
     */
    public static String[] splitFields(String line) {
        int count = 1;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '|') count++;
        }
        String[] fields = new String[count];
        int index = 0;
        int start = 0;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '|') {
                fields[index++] = line.substring(start, i);
                start = i + 1;
            }
        }
        fields[index] = line.substring(start);
        return fields;
    }

    /** Joins fields with the '|' separator, replacing separators inside data with '/'. */
    public static String joinFields(String[] fields) {
        String result = "";
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) result += "|";
            result += sanitize(fields[i]);
        }
        return result;
    }

    private static String sanitize(String s) {
        if (s == null) return "";
        return s.replace('|', '/');
    }
}
