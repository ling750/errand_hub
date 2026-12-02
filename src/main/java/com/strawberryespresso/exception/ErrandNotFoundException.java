package com.strawberryespresso.exception;

/** Custom exception when an errand id does not exist. */
public class ErrandNotFoundException extends Exception {

    public ErrandNotFoundException(String errandId) {
        super("Errand not found: " + errandId);
    }
}
