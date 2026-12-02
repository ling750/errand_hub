package com.strawberryespresso.ai;

/**
 * Thrown when the AI service cannot be reached (missing key, no internet).
 * Caught by callers so the program keeps working with a clear fallback message.
 * MANDATORY per course requirements.
 */
public class AIServiceException extends Exception {

    public AIServiceException(String message) {
        super(message);
    }

    public AIServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
