package com.strawberryespresso.fileio;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Shared .txt reading/writing helpers. All persistence goes through
 * plain text files with a documented format (see DATA_FILES.md).
 */
public final class TextFileUtil {

    private TextFileUtil() {
    }

    /**
     * Root folder holding data/, config.txt, reports/ and ai_log.txt.
     * Anchored to where this class was loaded from, walking up the folder
     * tree to the project root (the ancestor with data/ or pom.xml), so
     * files are found regardless of the working directory the app was
     * launched from. Covers both target/classes (Maven) and out/ (javac)
     * build layouts.
     */
    private static final String APP_ROOT = resolveAppRoot();

    private static String resolveAppRoot() {
        try {
            java.net.URL here = TextFileUtil.class.getResource("TextFileUtil.class");
            if (here != null) {
                java.io.File dir = new java.io.File(java.net.URI.create(here.toExternalForm()))
                        .getParentFile();
                while (dir != null) {
                    if (new java.io.File(dir, "data").isDirectory()
                            || new java.io.File(dir, "pom.xml").isFile()) {
                        return dir.getPath();
                    }
                    dir = dir.getParentFile();
                }
            }
        } catch (Exception ignored) {
            // fall back to the working directory below
        }
        return System.getProperty("user.dir");
    }

    /**
     * Resolves a path like "data/users.txt" against the app root instead
     * of the launch working directory, so data survives being run from
     * NetBeans, target/, or any other folder.
     */
    public static String resolve(String relativePath) {
        if (new java.io.File(relativePath).isAbsolute()) return relativePath;
        return new java.io.File(APP_ROOT, relativePath).getPath();
    }

    /** Reads the whole file; returns String[0] if the file does not exist yet. */
    public static String[] readLines(String path) {
        java.io.File f = new java.io.File(resolve(path));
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
        java.io.File f = new java.io.File(resolve(path));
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
