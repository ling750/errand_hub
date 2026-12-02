package com.strawberryespresso.exception;

/** Custom exception for invalid user input (payment <= 0, bad dates, empty fields). */
public class InvalidInputException extends Exception {

    public InvalidInputException(String message) {
        super(message);
    }
}
