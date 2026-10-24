package com.campusfind.controller;

import com.campusfind.dto.ItemReportForm;
import com.campusfind.dto.ItemStatusUpdateForm;
import com.campusfind.entity.Item;
import com.campusfind.entity.ItemHistory;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.InvalidStatusTransitionException;
import com.campusfind.service.ItemService;
import com.campusfind.service.StatusTransitionService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

import java.util.List;
import java.util.Set;

/**
 * Controller managing catalog browsing, multi-criteria filtering, item reporting forms,
 * detail views, and lifecycle status transition submissions.
 */
@Controller
@RequestMapping("/items")
public class ItemWebController {

    private final ItemService itemService;
    private final StatusTransitionService statusTransitionService;

    public ItemWebController(ItemService itemService,
                             StatusTransitionService statusTransitionService) {
        this.itemService = itemService;
        this.statusTransitionService = statusTransitionService;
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
    public String showReportLostForm(Model model) {
        if (!model.containsAttribute("itemForm")) {
            model.addAttribute("itemForm", new ItemReportForm(ReportType.LOST));
        }
        model.addAttribute("categories", ItemCategory.values());
        return "items/report-lost";
    }

    @PostMapping("/report/lost")
    public String submitReportLostForm(@Valid @ModelAttribute("itemForm") ItemReportForm form,
                                       BindingResult bindingResult,
                                       RedirectAttributes redirectAttributes,
                                       Model model) {
        form.setReportType(ReportType.LOST);

        if (bindingResult.hasErrors()) {
            model.addAttribute("categories", ItemCategory.values());
            return "items/report-lost";
        }

        Item savedItem = itemService.reportItem(form.toEntity(), form.getInitialRemarks());
        redirectAttributes.addFlashAttribute("successMessage",
                "Lost item successfully reported! Reference Ticket #" + savedItem.getId());
        return "redirect:/items/" + savedItem.getId();
    }

    @GetMapping("/report/found")
    public String showReportFoundForm(Model model) {
        if (!model.containsAttribute("itemForm")) {
            model.addAttribute("itemForm", new ItemReportForm(ReportType.FOUND));
        }
        model.addAttribute("categories", ItemCategory.values());
        return "items/report-found";
    }

    @PostMapping("/report/found")
    public String submitReportFoundForm(@Valid @ModelAttribute("itemForm") ItemReportForm form,
                                        BindingResult bindingResult,
                                        RedirectAttributes redirectAttributes,
                                        Model model) {
        form.setReportType(ReportType.FOUND);

        if (bindingResult.hasErrors()) {
            model.addAttribute("categories", ItemCategory.values());
            return "items/report-found";
        }

        Item savedItem = itemService.reportItem(form.toEntity(), form.getInitialRemarks());
        redirectAttributes.addFlashAttribute("successMessage",
                "Found item successfully registered! Reference Ticket #" + savedItem.getId());
        return "redirect:/items/" + savedItem.getId();
    }

    @GetMapping("/{id}")
    public String showItemDetails(@PathVariable Long id, Model model) {
        Item item = itemService.getItemById(id);
        List<ItemHistory> histories = itemService.getItemHistory(id);
        Set<ItemStatus> allowedTransitions = statusTransitionService.getAllowedTargetStatuses(
                item.getReportType(), item.getStatus()
        );

        model.addAttribute("item", item);
        model.addAttribute("histories", histories);
        model.addAttribute("allowedTransitions", allowedTransitions);

        if (!model.containsAttribute("statusForm")) {
            model.addAttribute("statusForm", new ItemStatusUpdateForm());
        }

        return "items/detail";
    }

    @PostMapping("/{id}/status")
    public String updateStatus(@PathVariable Long id,
                               @Valid @ModelAttribute("statusForm") ItemStatusUpdateForm form,
                               BindingResult bindingResult,
                               RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String errorMsg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Invalid status update input";
            redirectAttributes.addFlashAttribute("errorMessage", errorMsg);
            return "redirect:/items/" + id;
        }

        try {
            itemService.updateItemStatus(id, form.getNewStatus(), form.getRemarks(), form.getChangedBy());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Item status updated successfully to " + form.getNewStatus().getDisplayName());
        } catch (InvalidStatusTransitionException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        return "redirect:/items/" + id;
    }
}
