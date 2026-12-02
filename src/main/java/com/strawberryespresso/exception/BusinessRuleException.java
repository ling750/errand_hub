package com.strawberryespresso.exception;

/** Custom exception thrown when an action violates a business rule
 *  (accepting your own errand, wrong role, wrong status transition, etc.). */
public class BusinessRuleException extends Exception {

    public BusinessRuleException(String message) {
        super(message);
    }
}
