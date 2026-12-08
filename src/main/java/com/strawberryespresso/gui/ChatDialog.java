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
import javafx.scene.layout.StackPane;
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
    private final javafx.stage.Window owner;
    private final VBox messageList = new VBox(8);

    /** owner: the main window, so the dialog always stacks above it
     *  (an ownerless dialog can appear behind a maximized window). */
    public ChatDialog(ErrandHubService hub, User user, Errand errand, javafx.stage.Window owner) {
        this.hub = hub;
        this.user = user;
        this.errand = errand;
        this.owner = owner;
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

        // send icon overlaid inside the field's right end (reference: a
        // plain icon in the box, not a button) - a StackPane holds both
        // the field and the icon, the icon is the click target
        StackPane inputWithIcon = new StackPane();
        javafx.scene.control.Button send = buildSendIcon();
        StackPane.setAlignment(send, Pos.CENTER_RIGHT);
        StackPane.setMargin(send, new javafx.geometry.Insets(0, 8, 0, 0));
        inputWithIcon.getChildren().addAll(input, send);
        inputWithIcon.getStyleClass().add("chat-input-holder");
        box.getChildren().addAll(heading, scroll, inputWithIcon, error);

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Chat");
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/errandhub.css").toExternalForm());
        // a hidden cancel button type drives closing (and Esc): firing it
        // is the reliable path - setResult(null)+close() alone leaves the
        // dialog showing
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        dialog.setResult(null);
        Button hidden = (Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        // unmanaged as well as invisible: a merely invisible button keeps
        // its layout slot, leaving dead space below the input row
        hidden.setVisible(false);
        hidden.setManaged(false);
        // Enter in the input sends (the icon button keeps its own path)
        input.setOnAction(ev -> send.fire());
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
     * Bare icon click target from resources/images: send-icon.png at
     * rest, send.png while hovered or focused (the "active" glyph).
     * No background, border or shape - just the arrow glyph, matching
     * the reference's in-field icon. The field's own right padding
     * keeps typed text from running under the icon. Falls back to a
     * worded "Send" if the icons cannot be loaded so sending still works.
     */
    private javafx.scene.control.Button buildSendIcon() {
        javafx.scene.control.Button send = new javafx.scene.control.Button();
        send.getStyleClass().add("chat-send");
        send.setAccessibleText("Send message");

        javafx.scene.image.Image resting = loadImage("/images/send-icon.png");
        javafx.scene.image.Image active = loadImage("/images/send.png");

        if (resting != null) {
            javafx.scene.image.ImageView view = new javafx.scene.image.ImageView(resting);
            view.setFitWidth(18);
            view.setFitHeight(18);
            view.setMouseTransparent(true);
            send.setGraphic(view);
            if (active != null) {
                // swap to the focus/hover glyph, restore at rest
                send.focusedProperty().addListener((obs, was, is) ->
                        view.setImage(is ? active : resting));
                send.hoverProperty().addListener((obs, was, is) ->
                        view.setImage(is ? active : resting));
            }
        }
        if (send.getGraphic() == null) {
            send.setText("Send");
        }
        return send;
    }

    private javafx.scene.image.Image loadImage(String resource) {
        try (java.io.InputStream in = getClass().getResourceAsStream(resource)) {
            if (in != null) {
                javafx.scene.image.Image icon = new javafx.scene.image.Image(in);
                if (!icon.isError()) return icon;
            }
        } catch (Exception ignored) {
        }
        return null;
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
