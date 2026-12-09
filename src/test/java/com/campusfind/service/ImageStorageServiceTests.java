package com.campusfind.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;
import org.w3c.dom.Element;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.CopyOption;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageStorageServiceTests {

    @TempDir
    Path tempUploadDir;

    private ImageStorageServiceImpl storageService;

    private byte[] validPngBytes;
    private byte[] validJpegBytes;

    @BeforeEach
    void setUp() throws IOException {
        storageService = new ImageStorageServiceImpl(tempUploadDir.toString());
        storageService.init();
        validPngBytes = generateImageBytes(32, 24, "png", Color.BLUE);
        validJpegBytes = generateImageBytes(32, 24, "jpeg", Color.RED);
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
    @DisplayName("Valid PNG file is re-encoded cleanly with UUID filename and remains decodable")
    void validPngIsStoredSuccessfully() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "avatar.png", "image/png", validPngBytes
        );

        String storedFilename = storageService.storeImage(file);
        assertThat(storedFilename).isNotNull().endsWith(".png");

        Path savedPath = tempUploadDir.resolve(storedFilename);
        assertThat(Files.exists(savedPath)).isTrue();
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(savedPath)));
        assertThat(decoded).isNotNull();
        assertThat(decoded.getWidth()).isEqualTo(32);
        assertThat(decoded.getHeight()).isEqualTo(24);
    }

    @Test
    @DisplayName("Valid JPEG file is re-encoded cleanly with UUID filename and remains decodable")
    void validJpegIsStoredSuccessfully() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "item_picture.jpg", "image/jpeg", validJpegBytes
        );

        String storedFilename = storageService.storeImage(file);
        assertThat(storedFilename).isNotNull().endsWith(".jpg");

        Path savedPath = tempUploadDir.resolve(storedFilename);
        assertThat(Files.exists(savedPath)).isTrue();
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(savedPath)));
        assertThat(decoded).isNotNull();
        assertThat(decoded.getWidth()).isEqualTo(32);
        assertThat(decoded.getHeight()).isEqualTo(24);
    }

    @Test
    @DisplayName("JPEG EXIF and comment metadata segments are completely stripped from stored output")
    void jpegExifAndCommentMetadataStripped() throws IOException {
        byte[] jpegWithExif = injectJpegExifAndComment(
                validJpegBytes,
                "Exif\0\0GPS:37.7749,-122.4194;Camera=Pixel9Pro",
                "SecretOwnerComment"
        );
        assertThat(new String(jpegWithExif, StandardCharsets.ISO_8859_1))
                .contains("GPS:37.7749,-122.4194")
                .contains("SecretOwnerComment");

        MockMultipartFile file = new MockMultipartFile(
                "photo", "camera-photo.jpeg", "image/jpeg", jpegWithExif
        );
        String storedFilename = storageService.storeImage(file);
        byte[] storedBytes = Files.readAllBytes(tempUploadDir.resolve(storedFilename));

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(storedBytes));
        assertThat(decoded).isNotNull();
        assertThat(decoded.getWidth()).isEqualTo(32);
        assertThat(decoded.getHeight()).isEqualTo(24);

        String storedText = new String(storedBytes, StandardCharsets.ISO_8859_1);
        assertThat(storedText).doesNotContain("GPS:37.7749,-122.4194");
        assertThat(storedText).doesNotContain("Pixel9Pro");
        assertThat(storedText).doesNotContain("SecretOwnerComment");
        assertThat(extractJpegMarkerCodes(storedBytes))
                .doesNotContain(0xE1) // APP1 / EXIF
                .doesNotContain(0xFE); // COM
    }

    @Test
    @DisplayName("PNG ancillary text metadata chunks are stripped from stored output")
    void pngAncillaryTextMetadataStripped() throws IOException {
        byte[] pngWithText = generatePngWithTextMetadata(28, 20, "Author", "GPS_12.9716_ALICE_CAMERA");
        assertThat(new String(pngWithText, StandardCharsets.ISO_8859_1))
                .contains("GPS_12.9716_ALICE_CAMERA");
        assertThat(extractPngChunkTypes(pngWithText)).contains("tEXt");

        MockMultipartFile file = new MockMultipartFile(
                "photo", "screenshot.png", "image/png", pngWithText
        );
        String storedFilename = storageService.storeImage(file);
        byte[] storedBytes = Files.readAllBytes(tempUploadDir.resolve(storedFilename));

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(storedBytes));
        assertThat(decoded).isNotNull();
        assertThat(decoded.getWidth()).isEqualTo(28);
        assertThat(decoded.getHeight()).isEqualTo(20);

        String storedText = new String(storedBytes, StandardCharsets.ISO_8859_1);
        assertThat(storedText).doesNotContain("GPS_12.9716_ALICE_CAMERA");
        assertThat(extractPngChunkTypes(storedBytes))
                .doesNotContain("tEXt", "zTXt", "iTXt", "eXIf");
    }

    @Test
    @DisplayName("Corrupt PNG and JPEG payloads with valid magic headers are rejected without leaving partial files")
    void corruptImagesAreRejectedWithNoPartialFiles() throws IOException {
        byte[] corruptPng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                0x7F, 0x7F, 0x7F, 0x7F
        };
        MockMultipartFile corruptPngFile = new MockMultipartFile("photo", "corrupt.png", "image/png", corruptPng);
        assertThatThrownBy(() -> storageService.storeImage(corruptPngFile))
                .isInstanceOf(IllegalArgumentException.class);

        byte[] corruptJpg = new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
                0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
                0x11, 0x22, 0x33
        };
        MockMultipartFile corruptJpgFile = new MockMultipartFile("photo", "corrupt.jpg", "image/jpeg", corruptJpg);
        assertThatThrownBy(() -> storageService.storeImage(corruptJpgFile))
                .isInstanceOf(IllegalArgumentException.class);

        assertUploadDirectoryIsEmpty();
    }

    @Test
    @DisplayName("Unsupported image formats (GIF/BMP) disguised with allowed extensions are rejected")
    void unsupportedImageFormatEvenWithAllowedExtensionIsRejected() throws IOException {
        byte[] gifBytes = generateImageBytes(16, 16, "gif", Color.GREEN);
        MockMultipartFile gifAsPng = new MockMultipartFile("photo", "anim.png", "image/png", gifBytes);
        assertThatThrownBy(() -> storageService.storeImage(gifAsPng))
                .isInstanceOf(IllegalArgumentException.class);

        byte[] bmpBytes = generateImageBytes(16, 16, "bmp", Color.YELLOW);
        MockMultipartFile bmpAsJpg = new MockMultipartFile("photo", "bitmap.jpg", "image/jpeg", bmpBytes);
        assertThatThrownBy(() -> storageService.storeImage(bmpAsJpg))
                .isInstanceOf(IllegalArgumentException.class);

        assertUploadDirectoryIsEmpty();
    }

    @Test
    @DisplayName("Images exceeding width, height, or total pixel count limits are rejected before decode")
    void excessiveDimensionsOrPixelCountRejected() throws IOException {
        byte[] tooWidePng = generateImageBytes(ImageStorageServiceImpl.MAX_IMAGE_WIDTH + 1, 4, "png", Color.BLACK);
        MockMultipartFile wideFile = new MockMultipartFile("photo", "wide.png", "image/png", tooWidePng);
        assertThatThrownBy(() -> storageService.storeImage(wideFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dimensions exceed");

        byte[] tooTallPng = generateImageBytes(4, ImageStorageServiceImpl.MAX_IMAGE_HEIGHT + 1, "png", Color.BLACK);
        MockMultipartFile tallFile = new MockMultipartFile("photo", "tall.png", "image/png", tooTallPng);
        assertThatThrownBy(() -> storageService.storeImage(tallFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dimensions exceed");

        // 3600 x 3600 = 12,960,000 pixels > 12,000,000 limit while staying within 4096x4096 bounds
        byte[] tooManyPixelsPng = generateImageBytes(3600, 3600, "png", Color.WHITE);
        assertThat(tooManyPixelsPng.length).isLessThan((int) ImageStorageServiceImpl.MAX_FILE_SIZE);
        MockMultipartFile highResFile = new MockMultipartFile("photo", "highres.png", "image/png", tooManyPixelsPng);
        assertThatThrownBy(() -> storageService.storeImage(highResFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pixel limit");

        assertUploadDirectoryIsEmpty();
    }

    @Test
    @DisplayName("Disallowed file extension (e.g. .exe, .svg) is rejected")
    void disallowedExtensionIsRejected() {
        MockMultipartFile exeFile = new MockMultipartFile(
                "photo", "program.exe", "application/octet-stream", validPngBytes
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
    @DisplayName("Spoofed file with image extension but text content is rejected")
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
        MockMultipartFile mismatched = new MockMultipartFile(
                "photo", "image.jpg", "image/jpeg", validPngBytes
        );

        assertThatThrownBy(() -> storageService.storeImage(mismatched))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not match detected PNG content signature");
    }

    @Test
    @DisplayName("File exceeding 5MB quota is rejected without leaving files")
    void oversizedFileIsRejected() throws IOException {
        byte[] oversizedBytes = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(validPngBytes, 0, oversizedBytes, 0, validPngBytes.length);

        MockMultipartFile largeFile = new MockMultipartFile(
                "photo", "huge.png", "image/png", oversizedBytes
        );

        assertThatThrownBy(() -> storageService.storeImage(largeFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds maximum allowable limit");

        assertUploadDirectoryIsEmpty();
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
                "photo", "laptop.png", "image/png", validPngBytes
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

    @Test
    @DisplayName("Staged write creates temp file in upload directory, moves without ATOMIC_MOVE or REPLACE_EXISTING, and leaves no temp files")
    void stagedWriteSucceedsInSameDirectoryAndLeavesNoTempFiles() throws IOException {
        List<Path> createdTempFiles = new ArrayList<>();
        List<List<CopyOption>> moveAttempts = new ArrayList<>();

        ImageStorageServiceImpl inspectingService = new ImageStorageServiceImpl(tempUploadDir.toString()) {
            @Override
            Path createStagedTempFile(String targetExtension) throws IOException {
                Path tempFile = super.createStagedTempFile(targetExtension);
                createdTempFiles.add(tempFile);
                return tempFile;
            }

            @Override
            void moveFile(Path source, Path target, CopyOption... options) throws IOException {
                moveAttempts.add(Arrays.asList(options));
                super.moveFile(source, target, options);
            }
        };
        inspectingService.init();

        MockMultipartFile file = new MockMultipartFile(
                "photo", "staged.png", "image/png", validPngBytes
        );

        String storedFilename = inspectingService.storeImage(file);
        Path destination = tempUploadDir.resolve(storedFilename);

        assertThat(createdTempFiles).hasSize(1);
        assertThat(createdTempFiles.get(0).getParent()).isEqualTo(tempUploadDir.toAbsolutePath().normalize());
        assertThat(Files.exists(createdTempFiles.get(0))).isFalse();
        assertThat(moveAttempts).hasSize(1);
        assertThat(moveAttempts.get(0)).isEmpty();
        assertThat(moveAttempts.get(0))
                .doesNotContain(StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);

        assertThat(Files.exists(destination)).isTrue();
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(destination)));
        assertThat(decoded).isNotNull();
        assertNoTempFilesRemain();
    }

    @Test
    @DisplayName("Staged write rejects existing destination and preserves its contents without leaving temp files")
    void stagedWriteDoesNotOverwriteExistingDestinationFile() throws IOException {
        Path existingDestination = tempUploadDir.resolve("existing-target.png");
        byte[] sentinelContent = "existing-protected-content".getBytes(StandardCharsets.UTF_8);
        Files.write(existingDestination, sentinelContent);

        ImageStorageServiceImpl collidingService = new ImageStorageServiceImpl(tempUploadDir.toString()) {
            @Override
            String generateSafeFilename(String targetExtension) {
                return "existing-target.png";
            }
        };
        collidingService.init();

        MockMultipartFile file = new MockMultipartFile(
                "photo", "collision.png", "image/png", validPngBytes
        );

        assertThatThrownBy(() -> collidingService.storeImage(file))
                .isInstanceOf(FileAlreadyExistsException.class);
        assertThat(Files.readAllBytes(existingDestination)).isEqualTo(sentinelContent);
        assertNoTempFilesRemain();
    }

    @Test
    @DisplayName("Concurrent destination creation immediately before move fails with FileAlreadyExistsException and does not overwrite")
    void stagedWriteRejectsConcurrentCollisionRightBeforeMove() throws IOException {
        Path racedDestination = tempUploadDir.resolve("concurrent-target.png");
        byte[] sentinelContent = "concurrent-owner-content".getBytes(StandardCharsets.UTF_8);
        List<List<CopyOption>> moveAttempts = new ArrayList<>();

        ImageStorageServiceImpl racingService = new ImageStorageServiceImpl(tempUploadDir.toString()) {
            @Override
            String generateSafeFilename(String targetExtension) {
                return "concurrent-target.png";
            }

            @Override
            void moveFile(Path source, Path target, CopyOption... options) throws IOException {
                moveAttempts.add(Arrays.asList(options));
                // Simulate another process creating the destination immediately before Files.move runs
                Files.write(racedDestination, sentinelContent);
                super.moveFile(source, target, options);
            }
        };
        racingService.init();

        MockMultipartFile file = new MockMultipartFile(
                "photo", "race.png", "image/png", validPngBytes
        );

        assertThatThrownBy(() -> racingService.storeImage(file))
                .isInstanceOf(FileAlreadyExistsException.class);
        assertThat(moveAttempts).hasSize(1);
        assertThat(moveAttempts.get(0))
                .doesNotContain(StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        assertThat(Files.readAllBytes(racedDestination)).isEqualTo(sentinelContent);
        assertNoTempFilesRemain();
    }

    @Test
    @DisplayName("Temporary staged files are cleaned up on write or move failure")
    void stagedWriteCleansUpTempFileOnWriteOrMoveFailure() throws IOException {
        ImageStorageServiceImpl failingWriteService = new ImageStorageServiceImpl(tempUploadDir.toString()) {
            @Override
            void writeStagedBytes(Path tempFile, byte[] reencodedBytes) throws IOException {
                Files.write(tempFile, new byte[]{1, 2, 3});
                throw new IOException("Simulated write failure");
            }
        };
        failingWriteService.init();

        MockMultipartFile file = new MockMultipartFile(
                "photo", "write-fail.png", "image/png", validPngBytes
        );
        assertThatThrownBy(() -> failingWriteService.storeImage(file))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Simulated write failure");
        assertUploadDirectoryIsEmpty();

        ImageStorageServiceImpl failingMoveService = new ImageStorageServiceImpl(tempUploadDir.toString()) {
            @Override
            void moveFile(Path source, Path target, CopyOption... options) throws IOException {
                throw new IOException("Simulated move failure");
            }
        };
        failingMoveService.init();

        assertThatThrownBy(() -> failingMoveService.storeImage(file))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Simulated move failure");
        assertUploadDirectoryIsEmpty();
    }

    private void assertUploadDirectoryIsEmpty() throws IOException {
        try (var stream = Files.list(tempUploadDir)) {
            assertThat(stream.count()).isZero();
        }
    }

    private void assertNoTempFilesRemain() throws IOException {
        try (var stream = Files.list(tempUploadDir)) {
            assertThat(stream.filter(path -> path.getFileName().toString().endsWith(".tmp")).count()).isZero();
        }
    }

    private static byte[] generateImageBytes(int width, int height, String format, Color color) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = image.createGraphics();
        try {
            g2d.setColor(color);
            g2d.fillRect(0, 0, width, height);
        } finally {
            g2d.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, out)).isTrue();
        return out.toByteArray();
    }

    private static byte[] generatePngWithTextMetadata(int width, int height, String keyword, String value) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            IIOMetadata metadata = writer.getDefaultImageMetadata(
                    ImageTypeSpecifier.createFromBufferedImageType(BufferedImage.TYPE_INT_RGB), param);

            IIOMetadataNode root = new IIOMetadataNode("javax_imageio_png_1.0");
            IIOMetadataNode textNode = new IIOMetadataNode("tEXt");
            IIOMetadataNode entry = new IIOMetadataNode("tEXtEntry");
            entry.setAttribute("keyword", keyword);
            entry.setAttribute("value", value);
            textNode.appendChild(entry);
            root.appendChild(textNode);
            metadata.mergeTree("javax_imageio_png_1.0", root);

            writer.write(null, new IIOImage(image, null, metadata), param);
            ios.flush();
            return out.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    private static byte[] injectJpegExifAndComment(byte[] jpegBytes, String exifPayload, String commentPayload) throws IOException {
        assertThat(jpegBytes.length).isGreaterThan(2);
        assertThat(jpegBytes[0]).isEqualTo((byte) 0xFF);
        assertThat(jpegBytes[1]).isEqualTo((byte) 0xD8);

        byte[] exifData = exifPayload.getBytes(StandardCharsets.ISO_8859_1);
        byte[] commentData = commentPayload.getBytes(StandardCharsets.ISO_8859_1);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpegBytes, 0, 2); // SOI

        // APP1 segment
        int app1Len = exifData.length + 2;
        out.write(0xFF);
        out.write(0xE1);
        out.write((app1Len >> 8) & 0xFF);
        out.write(app1Len & 0xFF);
        out.write(exifData);

        // COM segment
        int comLen = commentData.length + 2;
        out.write(0xFF);
        out.write(0xFE);
        out.write((comLen >> 8) & 0xFF);
        out.write(comLen & 0xFF);
        out.write(commentData);

        out.write(jpegBytes, 2, jpegBytes.length - 2);
        return out.toByteArray();
    }

    private static List<Integer> extractJpegMarkerCodes(byte[] jpegBytes) {
        List<Integer> markers = new ArrayList<>();
        int i = 2;
        while (i + 1 < jpegBytes.length) {
            if ((jpegBytes[i] & 0xFF) != 0xFF) {
                i++;
                continue;
            }
            int code = jpegBytes[i + 1] & 0xFF;
            if (code == 0xFF) {
                i++;
                continue;
            }
            markers.add(code);
            if (code == 0xDA || code == 0xD9) { // SOS or EOI
                break;
            }
            if (i + 3 >= jpegBytes.length) {
                break;
            }
            int segLen = ((jpegBytes[i + 2] & 0xFF) << 8) | (jpegBytes[i + 3] & 0xFF);
            i += 2 + Math.max(2, segLen);
        }
        return markers;
    }

    private static List<String> extractPngChunkTypes(byte[] pngBytes) {
        List<String> chunks = new ArrayList<>();
        int offset = 8; // skip PNG signature
        while (offset + 8 <= pngBytes.length) {
            int length = ((pngBytes[offset] & 0xFF) << 24)
                    | ((pngBytes[offset + 1] & 0xFF) << 16)
                    | ((pngBytes[offset + 2] & 0xFF) << 8)
                    | (pngBytes[offset + 3] & 0xFF);
            String type = new String(Arrays.copyOfRange(pngBytes, offset + 4, offset + 8), StandardCharsets.US_ASCII);
            chunks.add(type);
            offset += 12 + Math.max(0, length);
        }
        return chunks;
    }
}
