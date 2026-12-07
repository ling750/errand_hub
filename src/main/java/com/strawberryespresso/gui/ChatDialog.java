package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.Message;
import com.strawberryespresso.model.User;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Chat dialog for one errand: message thread between the requester and
 * the assigned runner, with a message input. Access rules live in the
 * facade (only participants, only from acceptance onward).
 */
public class ChatDialog {

    private final ErrandHubService hub;
    private final User user;
    private final Errand errand;
    private final VBox messageList = new VBox(8);

    public ChatDialog(ErrandHubService hub, User user, Errand errand) {
        this.hub = hub;
        this.user = user;
        this.errand = errand;
    }

    /** Shows the dialog; Esc and Cancel close via the result-setting path. */
    public void show() {
        VBox box = new VBox(8);
        box.getStyleClass().add("login-card");

        Label heading = new Label("Chat about " + errand.getErrandId()
                + " - " + errand.getDescription());
        heading.getStyleClass().add("label-section");
        heading.setWrapText(true);
        heading.setMaxWidth(384);

        ScrollPane scroll = new ScrollPane(messageList);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(240);
        scroll.getStyleClass().add("chat-scroll");

        TextField input = new TextField();
        input.getStyleClass().add("field");
        input.setPromptText("Type a message (single line)");
        Label error = new Label();
        error.getStyleClass().add("label-error");
        error.setManaged(false);
        error.setAccessibleText("Chat error");

        Button send = new Button("Send");
        Button close = new Button("Close");
        close.getStyleClass().add("button-quiet");
        HBox buttons = new HBox(8);
        buttons.getChildren().addAll(send, close);

        box.getChildren().addAll(heading, scroll, input, error, buttons);

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Chat");
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        // a hidden cancel button type drives closing (and Esc): firing it
        // is the reliable path - setResult(null)+close() alone leaves the
        // dialog showing
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        dialog.setResult(null);
        Button hidden = (Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        hidden.setVisible(false);
        close.setOnAction(ev -> hidden.fire());
        send.setOnAction(ev -> {
            try {
                hub.sendMessage(user.getUserId(), errand.getErrandId(), input.getText().trim());
                input.clear();
                reloadThread();
            } catch (InvalidInputException | ErrandNotFoundException | BusinessRuleException ex) {
                error.setText(ex.getMessage());
                error.setManaged(true);
                sizeDialogToContent(dialog);
            }
        });

        reloadThread();
        dialog.showAndWait();
    }

    /**
     * A shown dialog keeps its initial window size, so content that grows
     * (an error label becoming managed) would squeeze the button row to
     * its minimum height. Resizing the window to the content prevents
     * that shrink.
     */
    private void sizeDialogToContent(Dialog<Void> dialog) {
        javafx.stage.Window window = dialog.getDialogPane().getScene() == null
                ? null : dialog.getDialogPane().getScene().getWindow();
        if (window != null) {
            window.sizeToScene();
        }
    }

    /** Loads the thread from the facade and renders the message rows. */
    private void reloadThread() {
        messageList.getChildren().clear();
        Message[] thread;
        try {
            if (errand.getRequesterId().equals(user.getUserId())) {
                thread = hub.messagesFor(errand.getErrandId(), user.getUserId());
            } else {
                thread = hub.messagesForRunner(errand.getErrandId(), user.getUserId());
            }
        } catch (ErrandNotFoundException | BusinessRuleException ex) {
            Label fail = new Label(ex.getMessage());
            fail.getStyleClass().add("label-error");
            messageList.getChildren().add(fail);
            return;
        }
        if (thread.length == 0) {
            Label empty = new Label("No messages yet - start the conversation.");
            empty.getStyleClass().add("label-muted");
            messageList.getChildren().add(empty);
            return;
        }
        for (int i = 0; i < thread.length; i++) {
            messageList.getChildren().add(messageRow(thread[i]));
        }
    }

    /** One message: sender + timestamp meta line above a bubble. Own
     *  messages align right with the tinted bubble, the other party
     *  aligns left with the neutral bubble. */
    private HBox messageRow(Message m) {
        boolean own = m.getSenderId().equals(user.getUserId());
        VBox bubble = new VBox(2);
        Label sender = new Label((own ? "You" : m.getSenderId()) + "  " + m.getTimestamp());
        sender.getStyleClass().add(own ? "label-sender-own" : "label-sender");
        Label text = new Label(m.getText());
        text.getStyleClass().add(own ? "chat-bubble-own" : "chat-bubble-other");
        text.setWrapText(true);
        text.setMaxWidth(300);
        bubble.getChildren().addAll(sender, text);

        HBox row = new HBox(8);
        row.setAlignment(own ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        row.getChildren().add(bubble);
        return row;
    }
}
