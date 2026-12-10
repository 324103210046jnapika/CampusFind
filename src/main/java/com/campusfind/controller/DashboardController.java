package com.campusfind.controller;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.security.CustomUserDetails;
import com.campusfind.service.ItemService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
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
 * Controller serving the role-scoped administrative and student dashboards.
 * Anonymous requests are never rendered and always redirected to the login page.
 */
@Controller
@PreAuthorize("isAuthenticated()")
public class DashboardController {

    private final ItemService itemService;

    public DashboardController(ItemService itemService) {
        this.itemService = itemService;
    }

    @GetMapping({"/", "/dashboard"})
    public String showDashboard(Model model, Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return "redirect:/login";
        }

        boolean isAdmin = isAdmin(authentication);
        model.addAttribute("isAdmin", isAdmin);

        if (isAdmin) {
            long totalCount = itemService.countTotalItems();
            long lostCount = itemService.countByReportType(ReportType.LOST);
            long foundCount = itemService.countByReportType(ReportType.FOUND);
            long resolvedCount = itemService.countByStatus(ItemStatus.RETURNED);

            // Verification & Custody Counts (Admin only)
            long inCustodyCount = itemService.countByStatus(ItemStatus.REPORTED_FOUND)
                    + itemService.countByStatus(ItemStatus.CLAIMED)
                    + itemService.countByStatus(ItemStatus.VERIFYING_OWNERSHIP);
            long pendingVerificationCount = itemService.countByStatus(ItemStatus.VERIFYING_OWNERSHIP)
                    + itemService.countByStatus(ItemStatus.POTENTIALLY_FOUND);

            Map<ItemCategory, Long> categoryCounts = new LinkedHashMap<>();
            for (ItemCategory cat : ItemCategory.values()) {
                categoryCounts.put(cat, itemService.countByCategory(cat));
            }

            Map<ItemStatus, Long> statusDistribution = itemService.getStatusDistribution();
            Map<ReportType, Long> reportTypeDistribution = itemService.getReportTypeDistribution();

            Page<Item> recentPage = itemService.searchItems(
                    null, null, null, null,
                    PageRequest.of(0, 6, Sort.by(Sort.Direction.DESC, "dateEvent"))
            );

            int recoveryRate = totalCount > 0 ? (int) Math.round(((double) resolvedCount / totalCount) * 100) : 0;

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
            model.addAttribute("recentItems", recentPage.getContent());
            model.addAttribute("verificationQueue", itemService.getVerificationQueue());
            model.addAttribute("recentActivities", itemService.getRecentGlobalActivity());

            model.addAttribute("myItems", Collections.emptyList());
            model.addAttribute("myItemCount", 0L);
            model.addAttribute("myRecoveredCount", 0L);
            model.addAttribute("myPendingCount", 0L);
            model.addAttribute("myActiveCount", 0L);
        } else {
            // Student view: strictly personal linked reports and metrics only (no global analytics or queues)
            List<Item> myItems = Collections.emptyList();
            if (authentication.getPrincipal() instanceof CustomUserDetails userDetails) {
                myItems = itemService.getItemsReportedByUser(userDetails.getId(), userDetails.getUsername());
            }

            long myItemCount = myItems.size();
            long myRecoveredCount = myItems.stream().filter(i -> i.getStatus() == ItemStatus.RETURNED).count();
            long myPendingCount = myItems.stream().filter(i ->
                    i.getStatus() == ItemStatus.POTENTIALLY_FOUND
                            || i.getStatus() == ItemStatus.VERIFYING_OWNERSHIP
                            || i.getStatus() == ItemStatus.CLAIMED
            ).count();
            long myActiveCount = myItems.stream().filter(i -> i.getStatus() != null && !i.getStatus().isTerminal()).count();

            model.addAttribute("myItems", myItems);
            model.addAttribute("myItemCount", myItemCount);
            model.addAttribute("myRecoveredCount", myRecoveredCount);
            model.addAttribute("myPendingCount", myPendingCount);
            model.addAttribute("myActiveCount", myActiveCount);
        }

        return "index";
    }

    private boolean isAuthenticatedUser(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    private boolean isAdmin(Authentication authentication) {
        return isAuthenticatedUser(authentication)
                && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    @GetMapping("/my-items")
    public String showMyItems(Model model, Authentication authentication) {
        if (!isAuthenticatedUser(authentication)) {
            return "redirect:/login";
        }
        return "redirect:/dashboard#my-reports";
    }
}
