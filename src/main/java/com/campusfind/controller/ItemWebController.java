package com.campusfind.controller;

import com.campusfind.dto.CatalogItemView;
import com.campusfind.dto.ItemReportForm;
import com.campusfind.dto.ItemStatusUpdateForm;
import com.campusfind.dto.MatchSuggestion;
import com.campusfind.dto.OwnerHistoryView;
import com.campusfind.dto.PublicItemView;
import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.entity.User;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.EmailDeliveryException;
import com.campusfind.exception.InvalidStatusTransitionException;
import com.campusfind.exception.ResourceNotFoundException;
import com.campusfind.repository.UserRepository;
import com.campusfind.security.CustomUserDetails;
import com.campusfind.service.EmailService;
import com.campusfind.service.ImageStorageService;
import com.campusfind.service.ItemMatchingService;
import com.campusfind.service.ItemService;
import com.campusfind.service.StatusTransitionService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.security.Principal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Controller managing catalog browsing, multi-criteria filtering, item reporting forms,
 * detail views, photo streaming, match suggestions, and lifecycle status transition submissions.
 */
@Controller
@RequestMapping("/items")
@PreAuthorize("isAuthenticated()")
public class ItemWebController {

    private static final Logger log = LoggerFactory.getLogger(ItemWebController.class);

    private static final String SELF_RECOVERY_ACTOR_LABEL = "Student Owner";
    private static final String ADMIN_DEFAULT_ACTOR_LABEL = "Campus Administration";

    private final ItemService itemService;
    private final StatusTransitionService statusTransitionService;
    private final ImageStorageService imageStorageService;
    private final ItemMatchingService itemMatchingService;
    private final EmailService emailService;
    private final UserRepository userRepository;

    public ItemWebController(ItemService itemService,
                             StatusTransitionService statusTransitionService,
                             ImageStorageService imageStorageService,
                             ItemMatchingService itemMatchingService,
                             EmailService emailService,
                             UserRepository userRepository) {
        this.itemService = itemService;
        this.statusTransitionService = statusTransitionService;
        this.imageStorageService = imageStorageService;
        this.itemMatchingService = itemMatchingService;
        this.emailService = emailService;
        this.userRepository = userRepository;
    }

    @GetMapping
    public String listItems(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) ReportType reportType,
                            @RequestParam(required = false) ItemCategory category,
                            @RequestParam(required = false) ItemStatus status,
                            @RequestParam(defaultValue = "0") int page,
                            @RequestParam(defaultValue = "10") int size,
                            Authentication authentication,
                            Model model) {
        if (!isAuthenticatedUser(authentication)) {
            return "redirect:/login";
        }

        // Enforce safe page boundary
        int pageIndex = Math.max(0, page);
        int pageSize = (size > 0 && size <= 50) ? size : 10;

        boolean isAdmin = isAdmin(authentication);
        boolean isStudent = isStudent(authentication);
        Long authenticatedUserId = isStudent
                ? resolveAuthenticatedUser(authentication).map(User::getId).orElse(null)
                : null;

        PageRequest pageRequest = PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Direction.DESC, "dateEvent"));
        Page<Item> rawPage = isAdmin
                ? itemService.searchItems(keyword, reportType, category, status, pageRequest)
                : itemService.searchPublicItems(keyword, reportType, category, status, pageRequest);

        Page<CatalogItemView> itemPage = rawPage.map(item -> {
            boolean canView = isAdmin || (isStudent && item.isOwnedBy(authenticatedUserId, null));
            return CatalogItemView.forViewer(item, canView);
        });

        model.addAttribute("itemsPage", itemPage);
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedReportType", reportType);
        model.addAttribute("selectedCategory", category);
        model.addAttribute("selectedStatus", status);

        // Enum lists for dropdown filters
        model.addAttribute("reportTypes", ReportType.values());
        model.addAttribute("categories", ItemCategory.values());
        model.addAttribute("statuses", ItemStatus.values());

        return "items/list";
    }

    @InitBinder("itemForm")
    public void initItemFormBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, "reporterEmail", new StringTrimmerEditor(true));
    }

    @GetMapping("/report/lost")
    public String showReportLostForm(Model model, Authentication authentication) {
        return showReportForm(ReportType.LOST, "items/report-lost", model, authentication);
    }

    @PostMapping("/report/lost")
    public String submitReportLostForm(@Valid @ModelAttribute("itemForm") ItemReportForm form,
                                       BindingResult bindingResult,
                                       RedirectAttributes redirectAttributes,
                                       Model model,
                                       Authentication authentication) {
        return submitReportForm(
                ReportType.LOST,
                "items/report-lost",
                "Lost item successfully reported! Reference Ticket #",
                form,
                bindingResult,
                redirectAttributes,
                model,
                authentication
        );
    }

    @GetMapping("/report/found")
    public String showReportFoundForm(Model model, Authentication authentication) {
        return showReportForm(ReportType.FOUND, "items/report-found", model, authentication);
    }

    @PostMapping("/report/found")
    public String submitReportFoundForm(@Valid @ModelAttribute("itemForm") ItemReportForm form,
                                        BindingResult bindingResult,
                                        RedirectAttributes redirectAttributes,
                                        Model model,
                                        Authentication authentication) {
        return submitReportForm(
                ReportType.FOUND,
                "items/report-found",
                "Found item successfully registered! Reference Ticket #",
                form,
                bindingResult,
                redirectAttributes,
                model,
                authentication
        );
    }

    private String showReportForm(ReportType reportType,
                                  String viewName,
                                  Model model,
                                  Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return "redirect:/login";
        }
        if (!model.containsAttribute("itemForm")) {
            ItemReportForm form = new ItemReportForm(reportType);
            if (!isAdmin(authentication)) {
                populateStudentIdentityFields(form, authentication);
            }
            model.addAttribute("itemForm", form);
        } else if (!isAdmin(authentication) && model.getAttribute("itemForm") instanceof ItemReportForm existingForm) {
            populateStudentIdentityFields(existingForm, authentication);
        }
        model.addAttribute("categories", ItemCategory.values());
        return viewName;
    }

    private String submitReportForm(ReportType reportType,
                                    String formViewName,
                                    String successMessagePrefix,
                                    ItemReportForm form,
                                    BindingResult bindingResult,
                                    RedirectAttributes redirectAttributes,
                                    Model model,
                                    Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return "redirect:/login";
        }
        form.setReportType(reportType);
        boolean adminIntake = isAdmin(authentication);

        User studentUser = null;
        if (!adminIntake) {
            studentUser = resolveAuthenticatedUser(authentication).orElse(null);
            if (studentUser == null) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "Unable to verify your CampusFind account. Please sign in again.");
                return "redirect:/login";
            }
        }

        if (hasRelevantValidationErrors(bindingResult, adminIntake)) {
            return renderValidationFailureView(formViewName, form, adminIntake, studentUser, model);
        }

        String imagePath = null;
        if (form.getPhoto() != null && !form.getPhoto().isEmpty()) {
            try {
                imagePath = imageStorageService.storeImage(form.getPhoto());
            } catch (IllegalArgumentException | SecurityException ex) {
                bindingResult.rejectValue("photo", "invalid.photo", ex.getMessage());
            } catch (IOException ex) {
                log.warn("Failed to store uploaded photo for report submission");
                bindingResult.rejectValue("photo", "upload.failed",
                        "Failed to store uploaded photo. Please verify the file and try again.");
            }
        }

        if (bindingResult.hasFieldErrors("photo") || hasRelevantValidationErrors(bindingResult, adminIntake)) {
            deleteNewlyStoredImageSafely(imagePath);
            return renderValidationFailureView(formViewName, form, adminIntake, studentUser, model);
        }

        Item item = form.toEntity();
        item.setImagePath(imagePath);

        String initialActor;
        if (!adminIntake) {
            // Students cannot spoof identity: bind report FK, email, and name to verified account
            item.setReporter(studentUser);
            item.setReporterEmail(studentUser.getEmail());
            item.setReporterName(studentUser.getFullName());
            initialActor = resolveStudentActorLabel(studentUser);
        } else {
            // Admins perform custody/staff intake: never auto-assign admin as owner
            String normalizedEmail = normalizeBlankToNull(item.getReporterEmail());
            item.setReporterEmail(normalizedEmail);
            if (normalizedEmail != null) {
                userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(item::setReporter);
            } else {
                item.setReporter(null);
            }
            initialActor = resolveAdminDisplayLabel(authentication);
        }

        try {
            Item savedItem = itemService.reportItem(item, form.getInitialRemarks(), initialActor);
            redirectAttributes.addFlashAttribute("successMessage",
                    successMessagePrefix + savedItem.getId());
            return "redirect:/items/" + savedItem.getId();
        } catch (RuntimeException ex) {
            deleteNewlyStoredImageSafely(imagePath);
            throw ex;
        }
    }

    private String renderValidationFailureView(String formViewName,
                                               ItemReportForm form,
                                               boolean adminIntake,
                                               User studentUser,
                                               Model model) {
        if (!adminIntake && studentUser != null) {
            form.setReporterName(studentUser.getFullName());
            form.setReporterEmail(studentUser.getEmail());
        }
        model.addAttribute("categories", ItemCategory.values());
        return formViewName;
    }

    private void deleteNewlyStoredImageSafely(String newlyStoredImagePath) {
        if (newlyStoredImagePath == null || newlyStoredImagePath.isBlank()) {
            return;
        }
        try {
            imageStorageService.deleteImage(newlyStoredImagePath);
        } catch (RuntimeException ex) {
            log.warn("Failed to clean up newly stored photo '{}' after submission failure", newlyStoredImagePath);
        }
    }

    private boolean hasRelevantValidationErrors(BindingResult bindingResult, boolean adminIntake) {
        if (!bindingResult.hasErrors()) {
            return false;
        }
        if (adminIntake) {
            return true;
        }
        if (bindingResult.hasGlobalErrors()) {
            return true;
        }
        return bindingResult.getFieldErrors().stream()
                .anyMatch(err -> !"reporterName".equals(err.getField()) && !"reporterEmail".equals(err.getField()));
    }

    @GetMapping("/{id}")
    public String showItemDetails(@PathVariable Long id, Model model, Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return "redirect:/login";
        }

        Item item = itemService.getItemById(id);

        boolean isAdmin = isAdmin(authentication);
        boolean isOwner = isStudent(authentication) && isOwnedByCurrentUser(item, authentication);
        boolean canViewFullDetails = isAdmin || isOwner;

        List<?> histories;
        if (isAdmin) {
            histories = itemService.getItemHistory(id);
        } else if (isOwner) {
            histories = itemService.getItemHistory(id).stream()
                    .map(OwnerHistoryView::from)
                    .toList();
        } else {
            histories = Collections.emptyList();
        }
        Set<ItemStatus> allowedTransitions = isAdmin
                ? statusTransitionService.getAllowedTargetStatuses(item.getReportType(), item.getStatus())
                : Collections.emptySet();
        List<MatchSuggestion> matches = isAdmin
                ? itemMatchingService.findMatchesForItem(item)
                : Collections.emptyList();

        model.addAttribute("item", canViewFullDetails ? item : PublicItemView.from(item));
        model.addAttribute("histories", histories);
        model.addAttribute("allowedTransitions", allowedTransitions);
        model.addAttribute("matches", matches);
        model.addAttribute("isOwner", isOwner);
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("canViewFullDetails", canViewFullDetails);

        if (isAdmin && !model.containsAttribute("statusForm")) {
            model.addAttribute("statusForm", new ItemStatusUpdateForm());
        }

        return "items/detail";
    }

    @PostMapping("/{id}/self-recover")
    public String selfRecoverItem(@PathVariable Long id,
                                 RedirectAttributes redirectAttributes,
                                 Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return "redirect:/login";
        }

        if (!isStudent(authentication)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Access denied: Only student accounts are permitted to self-recover lost item reports.");
            return "redirect:/items/" + id;
        }

        Item item = itemService.getItemById(id);

        // Ownership verification: ensure authenticated user is the original reporter
        if (!isOwnedByCurrentUser(item, authentication)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Access denied: You are only permitted to resolve your own lost item reports.");
            return "redirect:/items/" + id;
        }

        // Only applicable to LOST reports
        if (item.getReportType() != ReportType.LOST) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Self-recovery is only applicable to lost item reports.");
            return "redirect:/items/" + id;
        }

        // Terminal status check
        if (item.getStatus().isTerminal()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "This report has already reached a terminal status (" + item.getStatus().getDisplayName() + ").");
            return "redirect:/items/" + id;
        }

        try {
            itemService.updateItemStatus(
                    id,
                    ItemStatus.RETURNED,
                    "Self-recovered by student owner.",
                    SELF_RECOVERY_ACTOR_LABEL
            );
            redirectAttributes.addFlashAttribute("successMessage",
                    "Great news! Your lost item report has been resolved as self-recovered.");
        } catch (InvalidStatusTransitionException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        return "redirect:/items/" + id;
    }

    @PostMapping("/{id}/contact-owner")
    @PreAuthorize("hasRole('ADMIN')")
    public String contactOwner(@PathVariable Long id,
                               @RequestParam(value = "candidateId", required = false) Long candidateId,
                               RedirectAttributes redirectAttributes,
                               Principal principal) {
        if (principal == null) {
            return "redirect:/login";
        }

        // 1. Candidate ID presence validation
        if (candidateId == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "A matching candidate report must be specified to notify the lost item owner.");
            return "redirect:/items/" + id;
        }

        // 2. Distinct item validation: A report cannot be matched against itself
        if (id.equals(candidateId)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Invalid match candidate: A report cannot be matched against itself.");
            return "redirect:/items/" + id;
        }

        // 3. Retrieve target report and candidate report from database
        Item currentItem = itemService.getItemById(id);
        Item candidateItem;
        try {
            candidateItem = itemService.getItemById(candidateId);
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Candidate item not found with id: " + candidateId);
            return "redirect:/items/" + id;
        }

        // 4. Validate report types: One report must be LOST and the other must be FOUND
        ReportType type1 = currentItem.getReportType();
        ReportType type2 = candidateItem.getReportType();

        if (type1 == null || type2 == null ||
                !((type1 == ReportType.LOST && type2 == ReportType.FOUND)
                || (type1 == ReportType.FOUND && type2 == ReportType.LOST))) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Invalid report combination: Notification requires one LOST report and one matching FOUND report.");
            return "redirect:/items/" + id;
        }

        // 5. Verify that the candidate belongs to the actual active match suggestions for the selected report
        List<MatchSuggestion> matches = itemMatchingService.findMatchesForItem(currentItem);
        boolean isVerifiedMatch = matches.stream()
                .anyMatch(m -> m.candidateItem() != null && candidateId.equals(m.candidateItem().getId()));

        if (!isVerifiedMatch) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "The selected candidate (Ticket #" + candidateId + ") is not an active match suggestion for this report.");
            return "redirect:/items/" + id;
        }

        // 6. Identify the LOST report to determine the owner recipient
        Item lostItem = (type1 == ReportType.LOST) ? currentItem : candidateItem;
        Item foundItem = (type1 == ReportType.FOUND) ? currentItem : candidateItem;

        // 7. Verify recipient email in database (never trust client-supplied input)
        String recipientEmail = lostItem.getEffectiveReporterEmail();
        if (recipientEmail == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Unable to send notification: Lost item (Ticket #" + lostItem.getId() + ") has no registered reporter email address on file.");
            return "redirect:/items/" + id;
        }

        // 8. Dispatch notification email (status remains unchanged)
        try {
            emailService.sendPossibleMatchNotification(lostItem, foundItem);
            String maskedEmail = emailService.maskEmail(recipientEmail);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Notification email dispatched successfully to the registered owner of Ticket #" +
                            lostItem.getId() + " (" + maskedEmail + ").");
        } catch (EmailDeliveryException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        return "redirect:/items/" + id;
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public String updateStatus(@PathVariable Long id,
                               @Valid @ModelAttribute("statusForm") ItemStatusUpdateForm form,
                               BindingResult bindingResult,
                               RedirectAttributes redirectAttributes,
                               Principal principal) {
        if (principal == null) {
            return "redirect:/login";
        }
        if (bindingResult.hasErrors()) {
            String errorMsg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Invalid status update input";
            redirectAttributes.addFlashAttribute("errorMessage", errorMsg);
            return "redirect:/items/" + id;
        }

        try {
            String finalRemarks = form.getRemarks();
            if (form.getVerificationProofType() != null && !form.getVerificationProofType().isBlank()) {
                String proofPrefix = "[Proof Verified: " + form.getVerificationProofType().trim() + "] ";
                finalRemarks = (finalRemarks != null && !finalRemarks.isBlank())
                        ? proofPrefix + finalRemarks.trim()
                        : proofPrefix.trim();
            }

            String actor = resolveStatusActor(form.getChangedBy(), principal);

            itemService.updateItemStatus(id, form.getNewStatus(), finalRemarks, actor);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Item status updated successfully to " + form.getNewStatus().getDisplayName());
        } catch (InvalidStatusTransitionException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        return "redirect:/items/" + id;
    }

    private String resolveStatusActor(String submittedActor, Principal principal) {
        String trimmed = (submittedActor != null) ? submittedActor.trim() : "";
        if (trimmed.isEmpty() || "SYSTEM".equalsIgnoreCase(trimmed) || trimmed.contains("@")) {
            return resolveAdminDisplayLabel(principal);
        }
        return trimmed;
    }

    private boolean isAuthenticatedUser(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    private boolean isAdmin(Authentication authentication) {
        return isAuthenticatedUser(authentication) && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private boolean isStudent(Authentication authentication) {
        return isAuthenticatedUser(authentication) && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_STUDENT".equals(a.getAuthority()));
    }

    private Optional<User> resolveAuthenticatedUser(Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return Optional.empty();
        }
        if (authentication.getPrincipal() instanceof CustomUserDetails customDetails) {
            if (customDetails.getId() != null) {
                Optional<User> byId = userRepository.findById(customDetails.getId());
                if (byId.isPresent()) {
                    return byId;
                }
            }
            String username = customDetails.getUsername();
            if (username != null && !username.isBlank()) {
                return userRepository.findByEmailIgnoreCase(username.trim());
            }
            return Optional.empty();
        }
        String name = authentication.getName();
        if (name != null && !name.isBlank()) {
            return userRepository.findByEmailIgnoreCase(name.trim());
        }
        return Optional.empty();
    }

    private boolean isOwnedByCurrentUser(Item item, Authentication authentication) {
        if (item == null || !isAuthenticatedUser(authentication)) {
            return false;
        }
        Long authUserId = null;
        String authEmail = null;
        if (authentication.getPrincipal() instanceof CustomUserDetails customDetails) {
            authUserId = customDetails.getId();
            authEmail = customDetails.getUsername();
            if (authUserId == null && authEmail != null && !authEmail.isBlank()) {
                authUserId = userRepository.findByEmailIgnoreCase(authEmail.trim()).map(User::getId).orElse(null);
            }
        } else {
            authEmail = authentication.getName();
            if (authEmail != null && !authEmail.isBlank()) {
                authUserId = userRepository.findByEmailIgnoreCase(authEmail.trim()).map(User::getId).orElse(null);
            }
        }
        return item.isOwnedBy(authUserId, authEmail);
    }

    private void populateStudentIdentityFields(ItemReportForm form, Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return;
        }
        Optional<User> resolvedUser = resolveAuthenticatedUser(authentication);
        if (resolvedUser.isPresent()) {
            User user = resolvedUser.get();
            form.setReporterName(user.getFullName());
            form.setReporterEmail(user.getEmail());
            return;
        }
        if (authentication.getPrincipal() instanceof CustomUserDetails customDetails) {
            form.setReporterName(customDetails.getFullName());
            form.setReporterEmail(customDetails.getUsername());
        } else {
            form.setReporterEmail(authentication.getName());
        }
    }

    private String resolveStudentActorLabel(User studentUser) {
        if (studentUser != null && studentUser.getFullName() != null) {
            String trimmed = studentUser.getFullName().trim();
            if (!trimmed.isEmpty() && !trimmed.contains("@")) {
                return trimmed;
            }
        }
        return SELF_RECOVERY_ACTOR_LABEL;
    }

    private String normalizeBlankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String resolveAdminDisplayLabel(Principal principal) {
        if (principal instanceof Authentication auth && auth.getPrincipal() instanceof CustomUserDetails customUser) {
            String fullName = customUser.getFullName();
            if (fullName != null && !fullName.isBlank() && !fullName.contains("@")) {
                return fullName.trim();
            }
        }
        return ADMIN_DEFAULT_ACTOR_LABEL;
    }

    @GetMapping("/{id}/photo")
    public ResponseEntity<Resource> getItemPhoto(@PathVariable Long id, Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return ResponseEntity.notFound().build();
        }

        Item item;
        try {
            item = itemService.getItemById(id);
        } catch (ResourceNotFoundException ex) {
            return ResponseEntity.notFound().build();
        }

        boolean authorized = isAdmin(authentication) || isVerifiedDatabaseOwner(item, authentication);
        if (!authorized || item.getImagePath() == null || item.getImagePath().isBlank()) {
            return ResponseEntity.notFound().build();
        }

        try {
            Resource resource = imageStorageService.loadAsResource(item.getImagePath());
            String contentType = imageStorageService.getContentType(item.getImagePath());

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, contentType)
                    .header("X-Content-Type-Options", "nosniff")
                    .cacheControl(CacheControl.noStore())
                    .body(resource);
        } catch (IOException | SecurityException e) {
            return ResponseEntity.notFound().build();
        }
    }

    private boolean isVerifiedDatabaseOwner(Item item, Authentication authentication) {
        if (!isStudent(authentication)) {
            return false;
        }
        return resolveAuthenticatedUser(authentication)
                .map(User::getId)
                .map(userId -> item.isOwnedBy(userId, null))
                .orElse(false);
    }
}
