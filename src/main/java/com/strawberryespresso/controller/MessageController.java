package com.strawberryespresso.controller;

import com.strawberryespresso.fileio.TextFileUtil;
import com.strawberryespresso.model.Message;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Manages per-errand chat messages in plain arrays (no Collections).
 * Persists to messages.txt: messageId|errandId|senderId|text|timestamp
 * (single-line text only; '|' is stored as '/' by TextFileUtil).
 */
public class MessageController {

    private static final String FILE = "data/messages.txt";
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private Message[] messages;
    private int messageCount;
    private int nextId;

    public MessageController() {
        messages = new Message[200];
        messageCount = 0;
        nextId = 1;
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
            messages[messageCount++] = m;
            int num = extractIdNumber(f[0]);
            if (num >= nextId) nextId = num + 1;
        }
    }

    private void save() {
        String[] lines = new String[messageCount];
        for (int i = 0; i < messageCount; i++) {
            Message m = messages[i];
            lines[i] = TextFileUtil.joinFields(new String[] {
                    m.getMessageId(), m.getErrandId(), m.getSenderId(),
                    m.getText(), m.getTimestamp()});
        }
        TextFileUtil.writeLines(FILE, lines);
    }

    private int extractIdNumber(String messageId) {
        try {
            return Integer.parseInt(messageId.replaceAll("\\D", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
