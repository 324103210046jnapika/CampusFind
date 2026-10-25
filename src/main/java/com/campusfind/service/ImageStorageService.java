package com.campusfind.service;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Service defining secure operations for uploading, validating, and retrieving item evidence photos.
 */
public interface ImageStorageService {

    /**
     * Validates and stores an uploaded item photo.
     * Enforces allowlist (JPEG, PNG), 5MB size limit, and verifies actual binary magic bytes.
     *
     * @param file the multipart file to store (optional)
     * @return the generated safe filename (UUID.ext), or null if the file is null or empty
     * @throws IllegalArgumentException if the file exceeds size limits, has an unapproved extension, or fails magic byte verification
     * @throws IOException              if writing to storage fails
     * @throws SecurityException        if path traversal is attempted
     */
    String storeImage(MultipartFile file) throws IOException;

    /**
     * Loads a stored image as a Spring Resource for controlled streaming.
     *
     * @param filename the relative safe filename stored on disk
     * @return a readable Spring Resource pointing to the file
     * @throws IOException       if the file does not exist or cannot be read
     * @throws SecurityException if path traversal is attempted
     */
    Resource loadAsResource(String filename) throws IOException;

    /**
     * Resolves the MIME media type for the stored image file.
     *
     * @param filename the image filename
     * @return "image/png" for PNGs, "image/jpeg" for JPEGs
     */
    String getContentType(String filename);

    /**
     * Safely deletes an image file from storage if it exists.
     *
     * @param filename the relative filename to delete
     */
    void deleteImage(String filename);
}
