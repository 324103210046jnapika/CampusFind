package com.campusfind.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageStorageServiceTests {

    @TempDir
    Path tempUploadDir;

    private ImageStorageServiceImpl storageService;

    // Standard PNG magic bytes: 89 50 4E 47 0D 0A 1A 0A
    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, (byte) 0x50, (byte) 0x4E, (byte) 0x47,
            (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    // Standard JPEG magic bytes: FF D8 FF
    private static final byte[] VALID_JPEG_BYTES = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    @BeforeEach
    void setUp() {
        storageService = new ImageStorageServiceImpl(tempUploadDir.toString());
        storageService.init();
    }

    @Test
    @DisplayName("Null or empty file returns null safely (photo is optional)")
    void nullOrEmptyFileReturnsNull() throws IOException {
        assertThat(storageService.storeImage(null)).isNull();

        MockMultipartFile emptyFile = new MockMultipartFile(
                "photo", "empty.png", "image/png", new byte[0]
        );
        assertThat(storageService.storeImage(emptyFile)).isNull();
    }

    @Test
    @DisplayName("Valid PNG file is saved with UUID name and correct magic bytes")
    void validPngIsStoredSuccessfully() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "avatar.png", "image/png", VALID_PNG_BYTES
        );

        String storedFilename = storageService.storeImage(file);
        assertThat(storedFilename).isNotNull().endsWith(".png");

        Path savedPath = tempUploadDir.resolve(storedFilename);
        assertThat(Files.exists(savedPath)).isTrue();
        assertThat(Files.readAllBytes(savedPath)).isEqualTo(VALID_PNG_BYTES);
    }

    @Test
    @DisplayName("Valid JPEG file is saved with UUID name and correct extension")
    void validJpegIsStoredSuccessfully() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "item_picture.jpg", "image/jpeg", VALID_JPEG_BYTES
        );

        String storedFilename = storageService.storeImage(file);
        assertThat(storedFilename).isNotNull().endsWith(".jpg");

        Path savedPath = tempUploadDir.resolve(storedFilename);
        assertThat(Files.exists(savedPath)).isTrue();
        assertThat(Files.readAllBytes(savedPath)).isEqualTo(VALID_JPEG_BYTES);
    }

    @Test
    @DisplayName("Disallowed file extension (e.g. .exe, .svg, .sh) is rejected")
    void disallowedExtensionIsRejected() {
        MockMultipartFile exeFile = new MockMultipartFile(
                "photo", "program.exe", "application/octet-stream", VALID_PNG_BYTES
        );
        assertThatThrownBy(() -> storageService.storeImage(exeFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported file type");

        MockMultipartFile svgFile = new MockMultipartFile(
                "photo", "vector.svg", "image/svg+xml", "<svg></svg>".getBytes()
        );
        assertThatThrownBy(() -> storageService.storeImage(svgFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported file type");
    }

    @Test
    @DisplayName("Spoofed file with image extension but corrupt/text content is rejected")
    void spoofedContentFailsMagicByteCheck() {
        byte[] textContent = "This is a fake image pretending to be a JPG".getBytes();
        MockMultipartFile fakeJpg = new MockMultipartFile(
                "photo", "fake.jpg", "image/jpeg", textContent
        );

        assertThatThrownBy(() -> storageService.storeImage(fakeJpg))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("legitimate JPEG or PNG image binary signatures");
    }

    @Test
    @DisplayName("Mismatched extension and content is rejected")
    void mismatchedExtensionAndSignatureIsRejected() {
        // PNG content given a .jpg extension
        MockMultipartFile mismatched = new MockMultipartFile(
                "photo", "image.jpg", "image/jpeg", VALID_PNG_BYTES
        );

        assertThatThrownBy(() -> storageService.storeImage(mismatched))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not match detected PNG content signature");
    }

    @Test
    @DisplayName("File exceeding 5MB quota is rejected")
    void oversizedFileIsRejected() {
        byte[] oversizedBytes = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(VALID_PNG_BYTES, 0, oversizedBytes, 0, VALID_PNG_BYTES.length);

        MockMultipartFile largeFile = new MockMultipartFile(
                "photo", "huge.png", "image/png", oversizedBytes
        );

        assertThatThrownBy(() -> storageService.storeImage(largeFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds maximum allowable limit");
    }

    @Test
    @DisplayName("Directory traversal attempt in filename is blocked")
    void directoryTraversalAttemptIsBlocked() {
        assertThatThrownBy(() -> storageService.loadAsResource("../../../etc/passwd"))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("Directory traversal attack detected");
    }

    @Test
    @DisplayName("Loading non-existent file throws FileNotFoundException")
    void loadingNonExistentFileThrows() {
        assertThatThrownBy(() -> storageService.loadAsResource("missing-image.jpg"))
                .isInstanceOf(FileNotFoundException.class);
    }

    @Test
    @DisplayName("Stored file can be loaded as resource and deleted cleanly")
    void storeLoadAndDeleteLifecycle() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "laptop.png", "image/png", VALID_PNG_BYTES
        );

        String filename = storageService.storeImage(file);
        Resource resource = storageService.loadAsResource(filename);
        assertThat(resource.exists()).isTrue();
        assertThat(resource.isReadable()).isTrue();
        assertThat(storageService.getContentType(filename)).isEqualTo("image/png");

        storageService.deleteImage(filename);
        assertThatThrownBy(() -> storageService.loadAsResource(filename))
                .isInstanceOf(FileNotFoundException.class);
    }
}
