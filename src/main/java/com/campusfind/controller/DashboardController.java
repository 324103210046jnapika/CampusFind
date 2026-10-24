package com.campusfind.controller;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.service.ItemService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Controller serving the central administrative and student metrics dashboard.
 */
@Controller
public class DashboardController {

    private final ItemService itemService;

    public DashboardController(ItemService itemService) {
        this.itemService = itemService;
    }

    @GetMapping({"/", "/dashboard"})
    public String showDashboard(Model model) {
        long totalCount = itemService.countTotalItems();
        long lostCount = itemService.countByReportType(ReportType.LOST);
        long foundCount = itemService.countByReportType(ReportType.FOUND);
        long resolvedCount = itemService.countByStatus(ItemStatus.RETURNED);

        Map<ItemCategory, Long> categoryCounts = new LinkedHashMap<>();
        for (ItemCategory cat : ItemCategory.values()) {
            categoryCounts.put(cat, itemService.countByCategory(cat));
        }

        // Fetch latest 6 reports sorted by dateEvent desc
        Page<Item> recentPage = itemService.searchItems(
                null, null, null, null,
                PageRequest.of(0, 6, Sort.by(Sort.Direction.DESC, "dateEvent"))
        );

        model.addAttribute("totalCount", totalCount);
        model.addAttribute("lostCount", lostCount);
        model.addAttribute("foundCount", foundCount);
        model.addAttribute("resolvedCount", resolvedCount);
        model.addAttribute("categoryCounts", categoryCounts);
        model.addAttribute("recentItems", recentPage.getContent());

        return "index";
    }
}
