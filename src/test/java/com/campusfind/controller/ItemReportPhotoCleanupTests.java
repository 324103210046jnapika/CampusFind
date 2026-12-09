package com.campusfind.controller;

import com.campusfind.dto.ItemReportForm;
import com.campusfind.entity.Item;
import com.campusfind.entity.User;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.enums.Role;
import com.campusfind.repository.UserRepository;
import com.campusfind.security.CustomUserDetails;
import com.campusfind.service.EmailService;
import com.campusfind.service.ImageStorageService;
import com.campusfind.service.ImageStorageServiceImpl;
import com.campusfind.service.ItemMatchingService;
import com.campusfind.service.ItemService;
import com.campusfind.service.StatusTransitionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ItemReportPhotoCleanupTests {

    @TempDir
    Path tempUploadDir;

    private ImageStorageService imageStorageService;
    private ItemService itemService;
    private UserRepository userRepository;
    private ItemWebController controller;

    private User studentUser;
    private Authentication studentAuth;

    @BeforeEach
    void setUp() {
        ImageStorageServiceImpl realStorage = new ImageStorageServiceImpl(tempUploadDir.toString());
        realStorage.init();
        imageStorageService = spy(realStorage);

        itemService = mock(ItemService.class);
        userRepository = mock(UserRepository.class);

        controller = new ItemWebController(
                itemService,
                mock(StatusTransitionService.class),
                imageStorageService,
                mock(ItemMatchingService.class),
                mock(EmailService.class),
                userRepository
        );

        studentUser = new User("Priya Student", "priya.upload@college.edu", "ST100", "hash", Role.STUDENT);
        studentUser.setId(42L);
        when(userRepository.findById(42L)).thenReturn(Optional.of(studentUser));

        CustomUserDetails details = new CustomUserDetails(studentUser);
        studentAuth = new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    @DisplayName("Ordinary validation failure never calls storeImage() and leaves upload directory untouched")
    void ordinaryValidationErrorsNeverCallStoreImage() throws Exception {
        MockMultipartFile uploadedPhoto = validPng("client-secret-name.png");

        ItemReportForm form = validLostForm(uploadedPhoto);
        form.setTitle("   ");

        BindingResult bindingResult = new BeanPropertyBindingResult(form, "itemForm");
        bindingResult.rejectValue("title", "NotBlank", "Title is required");

        String view = controller.submitReportLostForm(
                form, bindingResult, new RedirectAttributesModelMap(), new ExtendedModelMap(), studentAuth);

        assertThat(view).isEqualTo("items/report-lost");
        verify(imageStorageService, never()).storeImage(any());
        verify(itemService, never()).reportItem(any(), any(), any());
        try (var stream = Files.list(tempUploadDir)) {
            assertThat(stream.count()).isZero();
        }
    }

    @Test
    @DisplayName("Valid ordinary form and photo invokes storeImage(), links UUID imagePath, and persists report")
    void validFormAndPhotoCallsStoreImageAndPersistsReport() throws Exception {
        MockMultipartFile uploadedPhoto = validPng("camera-evidence.png");
        ItemReportForm form = validLostForm(uploadedPhoto);
        BindingResult bindingResult = new BeanPropertyBindingResult(form, "itemForm");

        when(itemService.reportItem(any(Item.class), any(), any())).thenAnswer(invocation -> {
            Item arg = invocation.getArgument(0);
            arg.setId(701L);
            arg.setStatus(ItemStatus.REPORTED_LOST);
            return arg;
        });

        String view = controller.submitReportLostForm(
                form, bindingResult, new RedirectAttributesModelMap(), new ExtendedModelMap(), studentAuth);

        assertThat(view).isEqualTo("redirect:/items/701");
        verify(imageStorageService, times(1)).storeImage(uploadedPhoto);
        verify(imageStorageService, never()).deleteImage(any());
        verify(itemService, times(1)).reportItem(argThat(saved ->
                saved.getImagePath() != null
                        && saved.getImagePath().endsWith(".png")
                        && !saved.getImagePath().contains("camera-evidence")
                        && Files.exists(tempUploadDir.resolve(saved.getImagePath()))), any(), any());
    }

    @Test
    @DisplayName("Invalid photo validation failure prevents item persistence and leaves no stored file")
    void invalidPhotoRejectsSubmissionAndNeverPersistsItem() throws Exception {
        MockMultipartFile invalidPhoto = new MockMultipartFile(
                "photo", "spoofed.png", "image/png", "plain-text-not-png".getBytes()
        );
        ItemReportForm form = validLostForm(invalidPhoto);
        BindingResult bindingResult = new BeanPropertyBindingResult(form, "itemForm");

        String view = controller.submitReportLostForm(
                form, bindingResult, new RedirectAttributesModelMap(), new ExtendedModelMap(), studentAuth);

        assertThat(view).isEqualTo("items/report-lost");
        assertThat(bindingResult.hasFieldErrors("photo")).isTrue();
        verify(imageStorageService, times(1)).storeImage(invalidPhoto);
        verify(itemService, never()).reportItem(any(), any(), any());
        try (var stream = Files.list(tempUploadDir)) {
            assertThat(stream.count()).isZero();
        }
    }

    @Test
    @DisplayName("Persistence failure after valid photo upload deletes only the newly generated filename")
    void persistenceFailureCleansUpOnlyNewlyGeneratedFile() throws Exception {
        // Pre-existing files including one sharing the untrusted client originalFilename
        Path existingEvidence = tempUploadDir.resolve("existing-evidence.png");
        Path sameAsClientFilename = tempUploadDir.resolve("report-photo.png");
        Files.write(existingEvidence, new byte[]{1, 2, 3});
        Files.write(sameAsClientFilename, new byte[]{4, 5, 6});

        MockMultipartFile uploadedPhoto = validPng("report-photo.png");
        ItemReportForm form = validLostForm(uploadedPhoto);
        BindingResult bindingResult = new BeanPropertyBindingResult(form, "itemForm");

        when(itemService.reportItem(any(Item.class), any(), any()))
                .thenThrow(new DataIntegrityViolationException("Simulated persistence failure"));

        assertThatThrownBy(() -> controller.submitReportLostForm(
                form, bindingResult, new RedirectAttributesModelMap(), new ExtendedModelMap(), studentAuth))
                .isInstanceOf(DataIntegrityViolationException.class);

        verify(imageStorageService, times(1)).storeImage(uploadedPhoto);
        verify(imageStorageService, times(1)).deleteImage(argThat(deleted ->
                deleted != null
                        && deleted.endsWith(".png")
                        && !deleted.equals("report-photo.png")
                        && !deleted.equals("existing-evidence.png")));

        try (var stream = Files.list(tempUploadDir)) {
            List<String> remainingFiles = stream.map(p -> p.getFileName().toString()).toList();
            assertThat(remainingFiles).containsExactlyInAnyOrder("existing-evidence.png", "report-photo.png");
        }
    }

    private MockMultipartFile validPng(String originalFilename) throws java.io.IOException {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return new MockMultipartFile("photo", originalFilename, "image/png", out.toByteArray());
    }

    private ItemReportForm validLostForm(MockMultipartFile photo) {
        ItemReportForm form = new ItemReportForm(ReportType.LOST);
        form.setTitle("Silver Calculator");
        form.setCategory(ItemCategory.ELECTRONICS);
        form.setDescription("Calculator description");
        form.setLocation("Main Library");
        form.setDateEvent(LocalDateTime.of(2026, 12, 1, 10, 0));
        form.setPhoto(photo);
        return form;
    }
}
