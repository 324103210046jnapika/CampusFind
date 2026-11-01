package com.campusfind.repository;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic JPA Criteria specification builder for filtering and searching items.
 * Translates multi-criteria queries directly into indexed SQL WHERE clauses.
 */
public final class ItemSpecification {

    private ItemSpecification() {
        // Utility class
    }

    /**
     * Builds a composite specification matching keyword, report type, category, and status.
     *
     * @param keyword    search term matching title, description, or location (case-insensitive)
     * @param reportType filter by LOST or FOUND
     * @param category   filter by ItemCategory
     * @param status     filter by ItemStatus
     * @return Specification instance
     */
    public static Specification<Item> filter(String keyword,
                                            ReportType reportType,
                                            ItemCategory category,
                                            ItemStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. Keyword search across title, description, location, brand, and distinguishing features
            if (keyword != null && !keyword.trim().isEmpty()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                Predicate titleMatch = cb.like(cb.lower(root.get("title")), pattern);
                Predicate descMatch = cb.like(cb.lower(root.get("description")), pattern);
                Predicate locMatch = cb.like(cb.lower(root.get("location")), pattern);
                Predicate brandMatch = cb.like(cb.lower(cb.coalesce(root.get("brand"), "")), pattern);
                Predicate featuresMatch = cb.like(cb.lower(cb.coalesce(root.get("distinguishingFeatures"), "")), pattern);
                Predicate specificLocMatch = cb.like(cb.lower(cb.coalesce(root.get("specificLocationDetails"), "")), pattern);
                predicates.add(cb.or(titleMatch, descMatch, locMatch, brandMatch, featuresMatch, specificLocMatch));
            }

            // 2. Report type filter
            if (reportType != null) {
                predicates.add(cb.equal(root.get("reportType"), reportType));
            }

            // 3. Category filter
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }

            // 4. Status filter
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
