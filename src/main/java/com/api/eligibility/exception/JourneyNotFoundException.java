package com.api.eligibility.exception;

/**
 * Thrown when a journey name supplied in the API path variable has no corresponding
 * YAML configuration file loaded at startup.
 */
public class JourneyNotFoundException extends RuntimeException {

    public JourneyNotFoundException(String message) {
        super(message);
    }
}
