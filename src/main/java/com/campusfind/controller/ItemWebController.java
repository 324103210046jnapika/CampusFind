package com.campusfind.controller;

import com.campusfind.dto.ItemReportForm;
import com.campusfind.dto.ItemStatusUpdateForm;
import com.campusfind.dto.MatchSuggestion;
import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.EmailDeliveryException;
import com.campusfind.exception.InvalidStatusTransitionException;
import com.campusfind.exception.ResourceNotFoundException;
import com.campusfind.security.CustomUserDetails;
import com.campusfind.service.EmailService;
import com.campusfind.service.ImageStorageService;
import com.campusfind.service.ItemMatchingService;
import com.campusfind.service.ItemService;
import com.campusfind.service.StatusTransitionService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.security.Principal;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Controller managing catalog browsing, multi-criteria filtering, item reporting forms,
 * detail views, photo streaming, match suggestions, and lifecycle status transition submissions.
 */
@Controller
@RequestMapping("/items")
public class ItemWebController {

    private static final String SELF_RECOVERY_ACTOR_LABEL = "Student Owner";
    private static final String ADMIN_DEFAULT_ACTOR_LABEL = "Campus Administration";

    private final ItemService itemService;
    private final StatusTransitionService statusTransitionService;
    private final ImageStorageService imageStorageService;
    private final ItemMatchingService itemMatchingService;
    private final EmailService emailService;

    public ItemWebController(ItemService itemService,
                             StatusTransitionService statusTransitionService,
                             ImageStorageService imageStorageService,
                             ItemMatchingService itemMatchingService,
                             EmailService emailService) {
        this.itemService = itemService;
        this.statusTransitionService = statusTransitionService;
        this.imageStorageService = imageStorageService;
        this.itemMatchingService = itemMatchingService;
        this.emailService = emailService;
    }

    @GetMapping
    public String listItems(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) ReportType reportType,
                            @RequestParam(required = false) ItemCategory category,
                            @RequestParam(required = false) ItemStatus status,
                            @RequestParam(defaultValue = "0") int page,
                            @RequestParam(defaultValue = "10") int size,
                            Model model) {
        // Enforce safe page boundary
        int pageIndex = Math.max(0, page);
        int pageSize = (size > 0 && size <= 50) ? size : 10;

        PageRequest pageRequest = PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Direction.DESC, "dateEvent"));
        Page<Item> itemPage = itemService.searchItems(keyword, reportType, category, status, pageRequest);

        model.addAttribute("itemsPage", itemPage);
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

    @GetMapping("/report/lost")
    public String showReportLostForm(Model model, Principal principal) {
        if (!model.containsAttribute("itemForm")) {
            ItemReportForm form = new ItemReportForm(ReportType.LOST);
            if (principal != null) {
                form.setReporterEmail(principal.getName());
            }
            model.addAttribute("itemForm", form);
        }
        model.addAttribute("categories", ItemCategory.values());
        return "items/report-lost";
    }

    @PostMapping("/report/lost")
    public String submitReportLostForm(@Valid @ModelAttribute("itemForm") ItemReportForm form,
                                       BindingResult bindingResult,
                                       RedirectAttributes redirectAttributes,
                                       Model model,
                                       Principal principal) {
        form.setReportType(ReportType.LOST);

        String imagePath = null;
        if (form.getPhoto() != null && !form.getPhoto().isEmpty()) {
            try {
                imagePath = imageStorageService.storeImage(form.getPhoto());
            } catch (IllegalArgumentException ex) {
                bindingResult.rejectValue("photo", "invalid.photo", ex.getMessage());
            } catch (IOException ex) {
                bindingResult.rejectValue("photo", "upload.failed", "Failed to store image: " + ex.getMessage());
            }
        }

        if (bindingResult.hasErrors()) {
            model.addAttribute("categories", ItemCategory.values());
            return "items/report-lost";
        }

        Item item = form.toEntity();
        item.setImagePath(imagePath);
        if (principal != null && (item.getReporterEmail() == null || item.getReporterEmail().isBlank())) {
            item.setReporterEmail(principal.getName());
        }
        Item savedItem = itemService.reportItem(item, form.getInitialRemarks());
        redirectAttributes.addFlashAttribute("successMessage",
                "Lost item successfully reported! Reference Ticket #" + savedItem.getId());
        return "redirect:/items/" + savedItem.getId();
    }

    @GetMapping("/report/found")
    public String showReportFoundForm(Model model, Principal principal) {
        if (!model.containsAttribute("itemForm")) {
            ItemReportForm form = new ItemReportForm(ReportType.FOUND);
            if (principal != null) {
                form.setReporterEmail(principal.getName());
            }
            model.addAttribute("itemForm", form);
        }
        model.addAttribute("categories", ItemCategory.values());
        return "items/report-found";
    }

    @PostMapping("/report/found")
    public String submitReportFoundForm(@Valid @ModelAttribute("itemForm") ItemReportForm form,
                                        BindingResult bindingResult,
                                        RedirectAttributes redirectAttributes,
                                        Model model,
                                        Principal principal) {
        form.setReportType(ReportType.FOUND);

        String imagePath = null;
        if (form.getPhoto() != null && !form.getPhoto().isEmpty()) {
            try {
                imagePath = imageStorageService.storeImage(form.getPhoto());
            } catch (IllegalArgumentException ex) {
                bindingResult.rejectValue("photo", "invalid.photo", ex.getMessage());
            } catch (IOException ex) {
                bindingResult.rejectValue("photo", "upload.failed", "Failed to store image: " + ex.getMessage());
            }
        }

        if (bindingResult.hasErrors()) {
            model.addAttribute("categories", ItemCategory.values());
            return "items/report-found";
        }

        Item item = form.toEntity();
        item.setImagePath(imagePath);
        if (principal != null && (item.getReporterEmail() == null || item.getReporterEmail().isBlank())) {
            item.setReporterEmail(principal.getName());
        }
        Item savedItem = itemService.reportItem(item, form.getInitialRemarks());
        redirectAttributes.addFlashAttribute("successMessage",
                "Found item successfully registered! Reference Ticket #" + savedItem.getId());
        return "redirect:/items/" + savedItem.getId();
    }

    @GetMapping("/{id}")
    public String showItemDetails(@PathVariable Long id, Model model, Principal principal) {
        Item item = itemService.getItemById(id);
        List<ItemHistory> histories = itemService.getItemHistory(id);
        Set<ItemStatus> allowedTransitions = statusTransitionService.getAllowedTargetStatuses(
                item.getReportType(), item.getStatus()
        );
        List<MatchSuggestion> matches = itemMatchingService.findMatchesForItem(item);

        boolean isOwner = principal != null && item.getReporterEmail() != null
                && item.getReporterEmail().equalsIgnoreCase(principal.getName().trim());

        model.addAttribute("item", item);
        model.addAttribute("histories", histories);
        model.addAttribute("allowedTransitions", allowedTransitions);
        model.addAttribute("matches", matches);
        model.addAttribute("isOwner", isOwner);

        if (!model.containsAttribute("statusForm")) {
            model.addAttribute("statusForm", new ItemStatusUpdateForm());
        }

        return "items/detail";
    }

    @PostMapping("/{id}/self-recover")
    public String selfRecoverItem(@PathVariable Long id,
                                 RedirectAttributes redirectAttributes,
                                 Principal principal) {
        if (principal == null) {
            return "redirect:/login";
        }

        Item item = itemService.getItemById(id);

        // Ownership verification: ensure authenticated user is the original reporter
        if (item.getReporterEmail() == null || !item.getReporterEmail().equalsIgnoreCase(principal.getName().trim())) {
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
        if (lostItem.getReporterEmail() == null || lostItem.getReporterEmail().isBlank()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Unable to send notification: Lost item (Ticket #" + lostItem.getId() + ") has no registered reporter email address on file.");
            return "redirect:/items/" + id;
        }

        // 8. Dispatch notification email (status remains unchanged)
        try {
            emailService.sendPossibleMatchNotification(lostItem, foundItem);
            String maskedEmail = emailService.maskEmail(lostItem.getReporterEmail());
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
    public ResponseEntity<Resource> getItemPhoto(@PathVariable Long id) {
        Item item = itemService.getItemById(id);
        if (item.getImagePath() == null || item.getImagePath().isBlank()) {
            return ResponseEntity.notFound().build();
        }

        try {
            Resource resource = imageStorageService.loadAsResource(item.getImagePath());
            String contentType = imageStorageService.getContentType(item.getImagePath());

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, contentType)
                    .header("X-Content-Type-Options", "nosniff")
                    .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                    .body(resource);
        } catch (IOException | SecurityException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
