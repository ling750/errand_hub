package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.exception.BusinessRuleException;
import com.strawberryespresso.exception.ErrandNotFoundException;
import com.strawberryespresso.exception.InvalidInputException;
import com.strawberryespresso.model.Errand;
import com.strawberryespresso.model.Message;
import com.strawberryespresso.model.User;

import javafx.scene.control.Button;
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
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("button-quiet");
        send.setOnAction(ev -> {
            try {
                hub.sendMessage(user.getUserId(), errand.getErrandId(), input.getText().trim());
                input.clear();
                reloadThread();
            } catch (InvalidInputException | ErrandNotFoundException | BusinessRuleException ex) {
                error.setText(ex.getMessage());
                error.setManaged(true);
            }
        });
        HBox buttons = new HBox(8);
        buttons.getChildren().addAll(send, cancel);

        box.getChildren().addAll(heading, scroll, input, error, buttons);

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Chat");
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        // Esc must set a result, otherwise showAndWait blocks forever
        box.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, key -> {
            if (key.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                key.consume();
                dialog.setResult(null);
                dialog.close();
            }
        });
        cancel.setOnAction(ev -> {
            dialog.setResult(null);
            dialog.close();
        });

        reloadThread();
        dialog.showAndWait();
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

    /** One message: sender + timestamp line, then the text. Own messages marked. */
    private VBox messageRow(Message m) {
        VBox row = new VBox(2);
        boolean own = m.getSenderId().equals(user.getUserId());
        Label sender = new Label((own ? "You" : m.getSenderId()) + "  " + m.getTimestamp());
        sender.getStyleClass().add(own ? "label-sender-own" : "label-sender");
        Label text = new Label(m.getText());
        text.getStyleClass().add("chat-message");
        text.setWrapText(true);
        text.setMaxWidth(360);
        row.getChildren().addAll(sender, text);
        return row;
    }
}
