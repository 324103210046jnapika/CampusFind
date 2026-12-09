package com.campusfind.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Implementation of ImageStorageService enforcing multi-layer security:
 * 1. File size quota (max 5MB).
 * 2. Extension allowlist (jpg, jpeg, png).
 * 3. Binary magic-byte and extension/content consistency verification.
 * 4. Header-first image dimension and pixel-count validation prior to full decode.
 * 5. Metadata-stripping ImageIO decode and clean pixel re-encode (removes EXIF, GPS,
 *    camera details, and PNG ancillary chunks without third-party dependencies).
 * 6. UUID filename randomization and canonical path normalization.
 *
 * <p>Limitation: Built-in JDK {@link ImageIO} JPEG/PNG readers do not apply EXIF
 * orientation tags during decoding, so images are re-encoded strictly in their
 * raw pixel layout without EXIF-based rotation or silent distortion.
 */
@Service
public class ImageStorageServiceImpl implements ImageStorageService {

    private static final Logger log = LoggerFactory.getLogger(ImageStorageServiceImpl.class);

    static final long MAX_FILE_SIZE = 5L * 1024 * 1024; // 5 MB
    static final int MAX_IMAGE_WIDTH = 4096;
    static final int MAX_IMAGE_HEIGHT = 4096;
    static final long MAX_IMAGE_PIXELS = 12_000_000L;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png");

    private static final byte[] PNG_HEADER = new byte[]{
            (byte) 0x89, (byte) 0x50, (byte) 0x4E, (byte) 0x47,
            (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A
    };

    private final Path rootLocation;

    public ImageStorageServiceImpl(@Value("${app.upload.dir}") String uploadDir) {
        this.rootLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(rootLocation);
            log.info("Initialized secure image upload directory at: {}", rootLocation);
        } catch (IOException e) {
            log.error("Failed to initialize upload directory: {}", rootLocation, e);
            throw new IllegalStateException("Could not initialize upload storage location", e);
        }
    }

    @Override
    public String storeImage(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }

        // 1. File Size Verification
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("File size exceeds maximum allowable limit of 5MB");
        }

        // 2. Extension Verification
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || !originalFilename.contains(".")) {
            throw new IllegalArgumentException("Uploaded file must have a valid image extension (.jpg, .jpeg, or .png)");
        }

        String extension = originalFilename.substring(originalFilename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("Unsupported file type '." + extension + "'. Only JPEG and PNG are permitted.");
        }

        // 3. Binary Magic-Byte Content Verification
        byte[] uploadedBytes;
        try (InputStream is = file.getInputStream()) {
            uploadedBytes = is.readNBytes((int) MAX_FILE_SIZE + 1);
        }
        if (uploadedBytes.length > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("File size exceeds maximum allowable limit of 5MB");
        }

        boolean isPng = isPng(uploadedBytes);
        boolean isJpeg = isJpeg(uploadedBytes);

        if (!isPng && !isJpeg) {
            throw new IllegalArgumentException("File content does not match legitimate JPEG or PNG image binary signatures");
        }

        // Validate extension matches detected content
        if (isPng && !extension.equals("png")) {
            throw new IllegalArgumentException("File extension does not match detected PNG content signature");
        }
        if (isJpeg && !(extension.equals("jpg") || extension.equals("jpeg"))) {
            throw new IllegalArgumentException("File extension does not match detected JPEG content signature");
        }

        // 4. Dimension check, safe decode, and metadata-stripping re-encode in memory
        String formatName = isPng ? "png" : "jpeg";
        BufferedImage cleanImage = decodeAndSanitizeImage(uploadedBytes, formatName, isPng);
        byte[] reencodedBytes = encodeCleanImage(cleanImage, formatName);

        // 5. Safe Filename Generation & Path Traversal Defense
        String targetExtension = isPng ? ".png" : ".jpg";
        String safeFilename = generateSafeFilename(targetExtension);
        Path destinationFile = rootLocation.resolve(safeFilename).normalize();
        if (!destinationFile.startsWith(rootLocation)) {
            throw new SecurityException("Directory traversal attack detected");
        }

        // 6. Write sanitized bytes to a staged temp file in the same directory and move cleanly
        writeBytesStaged(reencodedBytes, destinationFile, targetExtension);

        log.info("Successfully stored uploaded image as '{}'", safeFilename);
        return safeFilename;
    }

    String generateSafeFilename(String targetExtension) {
        return UUID.randomUUID() + targetExtension;
    }

    private void writeBytesStaged(byte[] reencodedBytes, Path destinationFile, String targetExtension)
            throws IOException {
        Path tempFile = createStagedTempFile(targetExtension);
        try {
            writeStagedBytes(tempFile, reencodedBytes);
            // Move without ATOMIC_MOVE or REPLACE_EXISTING so existing targets fail with FileAlreadyExistsException;
            // plain Files.move prioritizes no-replace safety over guaranteed atomic movement across filesystems.
            moveFile(tempFile, destinationFile);
        } finally {
            cleanupTempFileQuietly(tempFile);
        }
    }

    Path createStagedTempFile(String targetExtension) throws IOException {
        Path tempFile = Files.createTempFile(rootLocation, ".upload-", targetExtension + ".tmp").normalize();
        if (!tempFile.startsWith(rootLocation)) {
            throw new SecurityException("Directory traversal attack detected");
        }
        return tempFile;
    }

    void writeStagedBytes(Path tempFile, byte[] reencodedBytes) throws IOException {
        Files.write(tempFile, reencodedBytes);
    }

    void moveFile(Path source, Path target, CopyOption... options) throws IOException {
        Files.move(source, target, options);
    }

    private BufferedImage decodeAndSanitizeImage(byte[] uploadedBytes, String expectedFormat, boolean isPng) {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(uploadedBytes))) {
            if (iis == null) {
                throw new IllegalArgumentException("Uploaded file is not a readable JPEG or PNG image");
            }

            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(expectedFormat);
            if (!readers.hasNext()) {
                throw new IllegalStateException("No ImageIO reader available for format: " + expectedFormat);
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                validateImageDimensions(width, height);

                BufferedImage decoded = reader.read(0);
                if (decoded == null) {
                    throw new IllegalArgumentException("Uploaded file contains unreadable or unsupported image content");
                }
                return copyPixelsWithoutMetadata(decoded, width, height, isPng);
            } finally {
                reader.dispose();
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (IIOException ex) {
            throw new IllegalArgumentException("Uploaded image content is corrupt or unsupported", ex);
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("Uploaded image content is malformed or cannot be processed", ex);
        }
    }

    private void validateImageDimensions(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Uploaded image has invalid dimensions");
        }
        if (width > MAX_IMAGE_WIDTH || height > MAX_IMAGE_HEIGHT) {
            throw new IllegalArgumentException(String.format(
                    "Image dimensions exceed maximum allowed size of %dx%d pixels", MAX_IMAGE_WIDTH, MAX_IMAGE_HEIGHT));
        }
        long totalPixels = (long) width * (long) height;
        if (totalPixels > MAX_IMAGE_PIXELS) {
            throw new IllegalArgumentException("Image resolution exceeds maximum allowable pixel limit");
        }
    }

    private BufferedImage copyPixelsWithoutMetadata(BufferedImage source, int width, int height, boolean preserveAlpha) {
        int targetType = (preserveAlpha && source.getColorModel().hasAlpha())
                ? BufferedImage.TYPE_INT_ARGB
                : BufferedImage.TYPE_INT_RGB;

        BufferedImage sanitized = new BufferedImage(width, height, targetType);
        Graphics2D g2d = sanitized.createGraphics();
        try {
            if (targetType == BufferedImage.TYPE_INT_RGB) {
                g2d.setColor(Color.WHITE);
                g2d.fillRect(0, 0, width, height);
            }
            g2d.drawImage(source, 0, 0, null);
        } finally {
            g2d.dispose();
        }
        return sanitized;
    }

    private byte[] encodeCleanImage(BufferedImage cleanImage, String formatName) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName(formatName);
        if (!writers.hasNext()) {
            throw new IllegalStateException("No ImageIO writer available for format: " + formatName);
        }

        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            if (ios == null) {
                throw new IOException("Unable to create ImageOutputStream for re-encoding");
            }
            writer.setOutput(ios);
            ImageWriteParam writeParam = writer.getDefaultWriteParam();
            writer.write(null, new IIOImage(cleanImage, null, null), writeParam);
            ios.flush();
            return baos.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    private void cleanupTempFileQuietly(Path tempFile) {
        if (tempFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException cleanupEx) {
            log.warn("Failed to clean up temporary staged image file", cleanupEx);
        }
    }

    @Override
    public Resource loadAsResource(String filename) throws IOException {
        if (filename == null || filename.isBlank()) {
            throw new FileNotFoundException("Filename cannot be null or empty");
        }

        Path file = rootLocation.resolve(filename).normalize();
        if (!file.startsWith(rootLocation)) {
            throw new SecurityException("Directory traversal attack detected: " + filename);
        }

        Resource resource = new UrlResource(file.toUri());
        if (resource.exists() && resource.isReadable()) {
            return resource;
        } else {
            throw new FileNotFoundException("File not found or unreadable: " + filename);
        }
    }

    @Override
    public String getContentType(String filename) {
        if (filename != null && filename.toLowerCase(Locale.ROOT).endsWith(".png")) {
            return "image/png";
        }
        return "image/jpeg";
    }

    @Override
    public void deleteImage(String filename) {
        if (filename == null || filename.isBlank()) {
            return;
        }
        try {
            Path file = rootLocation.resolve(filename).normalize();
            if (file.startsWith(rootLocation)) {
                Files.deleteIfExists(file);
                log.info("Deleted image file: {}", filename);
            }
        } catch (IOException e) {
            log.warn("Failed to delete image file: {}", filename, e);
        }
    }

    private boolean isPng(byte[] header) {
        if (header == null || header.length < 8) {
            return false;
        }
        for (int i = 0; i < 8; i++) {
            if (header[i] != PNG_HEADER[i]) {
                return false;
            }
        }
        return true;
    }

    private boolean isJpeg(byte[] header) {
        if (header == null || header.length < 3) {
            return false;
        }
        return (header[0] == (byte) 0xFF)
                && (header[1] == (byte) 0xD8)
                && (header[2] == (byte) 0xFF);
    }
}
