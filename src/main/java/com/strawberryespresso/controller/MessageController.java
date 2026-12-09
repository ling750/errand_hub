package com.strawberryespresso.controller;

import com.strawberryespresso.cloud.CloudSync;
import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Message;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Manages per-errand chat messages in plain arrays (no Collections).
 * Persists to messages.txt: messageId|errandId|senderId|text|timestamp
 * (single-line text only; '|' is stored as '/' by TextFileUtil).
 * Every save also mirrors changed records to the cloud (CloudSync).
 */
public class MessageController {

    private boolean pushSuppressed = false; // true during saveMerged

    private static final String FILE = "data/messages.txt";
    private static final String STORE = "messages";
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private Message[] messages;
    private int messageCount;
    private int nextId;
    private long[] updated;      // per-record updatedAt for cloud sync (LWW)
    private String[] lineCache;  // last-written txt line per record

    public MessageController() {
        messages = new Message[200];
        messageCount = 0;
        nextId = 1;
        updated = new long[200];
        lineCache = new String[200];
        load();
    }

    public int getMessageCount() { return messageCount; }

    /** Appends a message (id M%03d, timestamped now); null when full. */
    public Message add(String errandId, String senderId, String text) {
        if (messageCount >= messages.length) return null;
        Message m = new Message(String.format("M%03d", nextId++), errandId, senderId,
                text, LocalDateTime.now().format(TIME_FORMAT));
        messages[messageCount++] = m;
        save();
        return m;
    }

    /** All messages of one errand's thread, in chronological (file) order. */
    public Message[] findByErrand(String errandId) {
        Message[] temp = new Message[messageCount];
        int n = 0;
        for (int i = 0; i < messageCount; i++) {
            if (messages[i].getErrandId().equals(errandId)) temp[n++] = messages[i];
        }
        Message[] result = new Message[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
    }

    private void load() {
        String[] lines = TextFileUtil.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] f = TextFileUtil.splitFields(line);
            if (f.length < 5) continue;
            Message m = new Message(f[0], f[1], f[2], f[3], f[4]);
            messages[messageCount] = m;
            lineCache[messageCount] = line;
            messageCount++;
            int num = extractIdNumber(f[0]);
            if (num >= nextId) nextId = num + 1;
        }
    }

    /**
     * Deletes a whole errand's chat thread (called when the errand is
     * completed and the chat is no longer usable). Compacts the arrays,
     * rewrites the txt, and removes the records from the cloud too.
     */
    public void deleteByErrand(String errandId) {
        int removed = 0;
        for (int i = 0; i < messageCount; i++) {
            if (!messages[i].getErrandId().equals(errandId)) continue;
            CloudSync.delete(STORE, messages[i].getMessageId());
            removed++;
        }
        if (removed == 0) return;
        // compact: keep only messages of OTHER errands
        int kept = 0;
        for (int i = 0; i < messageCount; i++) {
            if (!messages[i].getErrandId().equals(errandId)) {
                messages[kept] = messages[i];
                lineCache[kept] = lineCache[i];
                updated[kept] = updated[i];
                kept++;
            }
        }
        for (int i = kept; i < messageCount; i++) {
            messages[i] = null;
            lineCache[i] = null;
            updated[i] = 0;
        }
        messageCount = kept;
        save();
    }

    void save() {
        String[] lines = new String[messageCount];
        String[] ids = new String[messageCount];
        long[] stamps = new long[messageCount];
        long now = System.currentTimeMillis();
        for (int i = 0; i < messageCount; i++) {
            Message m = messages[i];
            lines[i] = TextFileUtil.joinFields(new String[] {
                    m.getMessageId(), m.getErrandId(), m.getSenderId(),
                    m.getText(), m.getTimestamp()});
            if (lineCache[i] == null || !lineCache[i].equals(lines[i])) {
                updated[i] = now;
                lineCache[i] = lines[i];
            }
            ids[i] = m.getMessageId();
            stamps[i] = updated[i];
        }
        TextFileUtil.writeLines(FILE, lines);
        if (!pushSuppressed) CloudSync.pushAll(STORE, ids, lines, stamps);
    }

    /** Cloud pull support: replace-or-append one merged message line. */
    public void applyCloudRecord(String id, String line) {
        String[] f = TextFileUtil.splitFields(line);
        if (f.length < 5) return;
        Message m = new Message(id, f[1], f[2], f[3], f[4]);
        for (int i = 0; i < messageCount; i++) {
            if (messages[i].getMessageId().equals(id)) {
                messages[i] = m;
                lineCache[i] = line;
                return;
            }
        }
        if (messageCount >= messages.length) return;
        messages[messageCount] = m;
        lineCache[messageCount] = line;
        messageCount++;
        int num = extractIdNumber(id);
        if (num >= nextId) nextId = num + 1;
    }

    private int extractIdNumber(String messageId) {
        try {
            return Integer.parseInt(messageId.replaceAll("\\D", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Cloud-sync support: rewrites the local txt AND pushes records the
     * cloud has never seen (bootstrap of a fresh database). Changed
     * records push normally; unchanged ones only bootstrap once.
     */
    void syncAll() {
        save();
    }

    /**
     * Cloud-merge support: rewrites the local txt after a startup cloud
     * merge WITHOUT pushing (records came from the cloud; their stamps
     * stay unchanged so they are not bounced back).
     */
    void saveMerged() {
        pushSuppressed = true;
        try {
            save();
        } finally {
            pushSuppressed = false;
        }
    }
}
