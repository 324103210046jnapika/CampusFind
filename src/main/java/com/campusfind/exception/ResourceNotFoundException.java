package com.campusfind.exception;

/**
 * Thrown when an item or related entity is not found in the persistence store.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
