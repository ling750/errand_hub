package com.strawberryespresso.model;

/** One chat message between the requester and the assigned runner of an errand. */
public class Message {

    private String messageId;    // M + zero-padded, e.g. M001
    private String errandId;
    private String senderId;
    private String text;
    private String timestamp;    // yyyy-MM-dd HH:mm, stamped when sent

    public Message(String messageId, String errandId, String senderId, String text, String timestamp) {
        this.messageId = messageId;
        this.errandId = errandId;
        this.senderId = senderId;
        this.text = text;
        this.timestamp = timestamp;
    }

    public String getMessageId() { return messageId; }
    public String getErrandId() { return errandId; }
    public String getSenderId() { return senderId; }
    public String getText() { return text; }
    public String getTimestamp() { return timestamp; }
}
