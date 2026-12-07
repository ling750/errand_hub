package com.strawberryespresso;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.stage.Stage;

/** Quick probe: which programmatic path applies the TextFormatter filter? */
public class FormatterProbe extends Application {
    @Override
    public void start(Stage stage) {
        TextField tf = new TextField();
        tf.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().length() <= 5 ? change : null));
        tf.insertText(0, "123456789");
        System.out.println("field insertText9 len=" + tf.getText().length());
        tf.insertText(0, "12");
        System.out.println("field insertText2 len=" + tf.getText().length());
        TextArea ta = new TextArea();
        ta.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().length() <= 5 ? change : null));
        ta.insertText(0, "abcde");
        System.out.println("area insertText5 len=" + ta.getText().length());
        ta.insertText(5, "fghij");
        System.out.println("area insertText5again len=" + ta.getText().length());
        Platform.exit();
    }
    public static void main(String[] args) { launch(args); }
}
