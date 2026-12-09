package com.campusfind.controller;

import com.campusfind.dto.PublicItemView;
import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.security.CustomUserDetails;
import com.campusfind.service.ItemService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller serving the central administrative and student metrics dashboard,
 * featuring interactive analytics, verification queue review, personal item tracking,
 * and real database recovery figures.
 */
@Controller
public class DashboardController {

    private final ItemService itemService;

    public DashboardController(ItemService itemService) {
        this.itemService = itemService;
    }

    @GetMapping({"/", "/dashboard"})
    public String showDashboard(Model model, Authentication authentication) {
        long totalCount = itemService.countTotalItems();
        long lostCount = itemService.countByReportType(ReportType.LOST);
        long foundCount = itemService.countByReportType(ReportType.FOUND);
        long resolvedCount = itemService.countByStatus(ItemStatus.RETURNED);

        // Verification & Custody Counts
        long inCustodyCount = itemService.countByStatus(ItemStatus.REPORTED_FOUND)
                + itemService.countByStatus(ItemStatus.CLAIMED)
                + itemService.countByStatus(ItemStatus.VERIFYING_OWNERSHIP);
        long pendingVerificationCount = itemService.countByStatus(ItemStatus.VERIFYING_OWNERSHIP)
                + itemService.countByStatus(ItemStatus.POTENTIALLY_FOUND);

        Map<ItemCategory, Long> categoryCounts = new LinkedHashMap<>();
        for (ItemCategory cat : ItemCategory.values()) {
            categoryCounts.put(cat, itemService.countByCategory(cat));
        }

        // Status & ReportType Distributions for Interactive Analytics
        Map<ItemStatus, Long> statusDistribution = itemService.getStatusDistribution();
        Map<ReportType, Long> reportTypeDistribution = itemService.getReportTypeDistribution();

        // Fetch latest 6 reports sorted by dateEvent desc
        Page<Item> recentPage = itemService.searchItems(
                null, null, null, null,
                PageRequest.of(0, 6, Sort.by(Sort.Direction.DESC, "dateEvent"))
        );

        int recoveryRate = totalCount > 0 ? (int) Math.round(((double) resolvedCount / totalCount) * 100) : 0;

        // User-Specific Data (if authenticated student)
        List<Item> myItems = Collections.emptyList();
        long myItemCount = 0;
        long myRecoveredCount = 0;
        long myPendingCount = 0;

        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails userDetails) {
            Long userId = userDetails.getId();
            String email = userDetails.getUsername();
            myItems = itemService.getItemsReportedByUser(userId, email);
            myItemCount = myItems.size();
            myRecoveredCount = myItems.stream().filter(i -> i.getStatus() == ItemStatus.RETURNED).count();
            myPendingCount = myItems.stream().filter(i ->
                    i.getStatus() == ItemStatus.POTENTIALLY_FOUND ||
                    i.getStatus() == ItemStatus.VERIFYING_OWNERSHIP ||
                    i.getStatus() == ItemStatus.CLAIMED
            ).count();
        }

        boolean isAdmin = isAdmin(authentication);

        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("totalCount", totalCount);
        model.addAttribute("lostCount", lostCount);
        model.addAttribute("foundCount", foundCount);
        model.addAttribute("resolvedCount", resolvedCount);
        model.addAttribute("inCustodyCount", inCustodyCount);
        model.addAttribute("pendingVerificationCount", pendingVerificationCount);
        model.addAttribute("recoveryRate", recoveryRate);
        model.addAttribute("categoryCounts", categoryCounts);
        model.addAttribute("statusDistribution", statusDistribution);
        model.addAttribute("reportTypeDistribution", reportTypeDistribution);

        if (isAdmin) {
            model.addAttribute("recentItems", recentPage.getContent());
            model.addAttribute("verificationQueue", itemService.getVerificationQueue());
            model.addAttribute("recentActivities", itemService.getRecentGlobalActivity());
        } else {
            model.addAttribute("recentItems", recentPage.getContent().stream().map(PublicItemView::from).toList());
        }

        // Student-specific model attributes (strictly linked reporter FK records)
        model.addAttribute("myItems", myItems);
        model.addAttribute("myItemCount", myItemCount);
        model.addAttribute("myRecoveredCount", myRecoveredCount);
        model.addAttribute("myPendingCount", myPendingCount);

        return "index";
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    @GetMapping("/my-items")
    public String showMyItems(Model model, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails)) {
            return "redirect:/login";
        }
        return "redirect:/dashboard#my-reports";
    }
}
