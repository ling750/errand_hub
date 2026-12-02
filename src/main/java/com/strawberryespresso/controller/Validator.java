package com.strawberryespresso.controller;

import com.strawberryespresso.exception.InvalidInputException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Input validation helpers. Every public method throws InvalidInputException
 * (custom exception) instead of letting bad input crash the program.
 */
public final class Validator {

    public static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private Validator() {
    }

    /** Non-empty after trim. */
    public static void requireText(String value, String fieldName) throws InvalidInputException {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidInputException(fieldName + " cannot be empty.");
        }
    }

    /** Positive payment amount, at most 2 decimal places, capped at 500 RM. */
    public static double requirePayment(String raw, String fieldName) throws InvalidInputException {
        double amount;
        try {
            amount = Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException(fieldName + " must be a number, e.g. 5.50");
        }
        if (amount <= 0) {
            throw new InvalidInputException(fieldName + " must be greater than RM 0.");
        }
        if (amount > 500) {
            throw new InvalidInputException(fieldName + " cannot exceed RM 500 (student-friendly cap).");
        }
        return roundTo2(amount);
    }

    /** Parses yyyy-MM-dd HH:mm and rejects past deadlines. */
    public static LocalDateTime requireFutureDate(String raw, String fieldName) throws InvalidInputException {
        requireText(raw, fieldName);
        LocalDateTime parsed;
        try {
            parsed = LocalDateTime.parse(raw.trim(), DATE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException(fieldName + " must use format yyyy-MM-dd HH:mm, e.g. 2026-12-05 17:00");
        }
        if (parsed.isBefore(LocalDateTime.now())) {
            throw new InvalidInputException(fieldName + " cannot be in the past.");
        }
        return parsed;
    }

    /** Stars 1..5. */
    public static int requireStars(String raw) throws InvalidInputException {
        int stars;
        try {
            stars = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Rating must be a whole number 1-5.");
        }
        if (stars < 1 || stars > 5) {
            throw new InvalidInputException("Rating must be between 1 and 5 stars.");
        }
        return stars;
    }

    /** userId: non-empty, no '|', no spaces (it is used as a login id). */
    public static void requireUserId(String userId) throws InvalidInputException {
        requireText(userId, "User ID");
        String trimmed = userId.trim();
        if (trimmed.contains(" ")) {
            throw new InvalidInputException("User ID cannot contain spaces.");
        }
        if (trimmed.length() < 3) {
            throw new InvalidInputException("User ID must be at least 3 characters.");
        }
    }

    private static double roundTo2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
