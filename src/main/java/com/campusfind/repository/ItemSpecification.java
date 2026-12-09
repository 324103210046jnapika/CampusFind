package com.campusfind.repository;

import com.campusfind.dto.PublicItemView;
import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
        return filterWithVisibility(keyword, reportType, category, status, true);
    }

    /**
     * Builds a restricted specification for public and non-admin searches, matching keyword
     * solely against safe public metadata (enum labels and generalized campus zone labels)
     * so raw user-entered titles, exact locations, and private fields cannot be probed.
     */
    public static Specification<Item> filterPublic(String keyword,
                                                  ReportType reportType,
                                                  ItemCategory category,
                                                  ItemStatus status) {
        return filterWithVisibility(keyword, reportType, category, status, false);
    }

    private static Specification<Item> filterWithVisibility(String keyword,
                                                            ReportType reportType,
                                                            ItemCategory category,
                                                            ItemStatus status,
                                                            boolean includePrivateFields) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (keyword != null && !keyword.trim().isEmpty()) {
                String normalized = keyword.trim().toLowerCase(Locale.ROOT);
                if (includePrivateFields) {
                    String pattern = "%" + normalized + "%";
                    Predicate titleMatch = cb.like(cb.lower(root.get("title")), pattern);
                    Predicate descMatch = cb.like(cb.lower(root.get("description")), pattern);
                    Predicate locMatch = cb.like(cb.lower(root.get("location")), pattern);
                    Predicate brandMatch = cb.like(cb.lower(cb.coalesce(root.get("brand"), "")), pattern);
                    Predicate featuresMatch = cb.like(cb.lower(cb.coalesce(root.get("distinguishingFeatures"), "")), pattern);
                    Predicate specificLocMatch = cb.like(cb.lower(cb.coalesce(root.get("specificLocationDetails"), "")), pattern);
                    predicates.add(cb.or(titleMatch, descMatch, locMatch, brandMatch, featuresMatch, specificLocMatch));
                } else {
                    predicates.add(buildPublicKeywordPredicate(root, cb, normalized));
                }
            }

            if (reportType != null) {
                predicates.add(cb.equal(root.get("reportType"), reportType));
            }

            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static Predicate buildPublicKeywordPredicate(Root<Item> root,
                                                         CriteriaBuilder cb,
                                                         String normalizedKeyword) {
        List<Predicate> matches = new ArrayList<>();

        for (ItemCategory cat : ItemCategory.values()) {
            if (cat.getDisplayName().toLowerCase(Locale.ROOT).contains(normalizedKeyword)
                    || cat.name().toLowerCase(Locale.ROOT).contains(normalizedKeyword)) {
                matches.add(cb.equal(root.get("category"), cat));
            }
        }
        for (ReportType rt : ReportType.values()) {
            if (rt.getDisplayName().toLowerCase(Locale.ROOT).contains(normalizedKeyword)
                    || rt.name().toLowerCase(Locale.ROOT).contains(normalizedKeyword)) {
                matches.add(cb.equal(root.get("reportType"), rt));
            }
        }
        for (ItemStatus st : ItemStatus.values()) {
            if (st.getDisplayName().toLowerCase(Locale.ROOT).contains(normalizedKeyword)
                    || st.name().toLowerCase(Locale.ROOT).contains(normalizedKeyword)) {
                matches.add(cb.equal(root.get("status"), st));
            }
        }

        Expression<String> paddedLoc = buildBoundaryPaddedLocationExpression(root, cb);
        List<PublicItemView.CampusZone> zones = PublicItemView.getApprovedCampusZones();
        List<Predicate> earlierZonePredicates = new ArrayList<>();
        List<Predicate> allZonePredicates = new ArrayList<>();

        for (PublicItemView.CampusZone zone : zones) {
            Predicate zonePredicate = buildZoneMatchPredicate(cb, paddedLoc, zone);
            allZonePredicates.add(zonePredicate);
            boolean matchesZoneLabelOrAlias = zone.publicLabel().toLowerCase(Locale.ROOT).contains(normalizedKeyword)
                    || zone.matchTerms().contains(normalizedKeyword);
            if (matchesZoneLabelOrAlias) {
                if (earlierZonePredicates.isEmpty()) {
                    matches.add(zonePredicate);
                } else {
                    matches.add(cb.and(zonePredicate, cb.not(cb.or(earlierZonePredicates.toArray(new Predicate[0])))));
                }
            }
            earlierZonePredicates.add(zonePredicate);
        }

        if (PublicItemView.DEFAULT_CAMPUS_AREA.toLowerCase(Locale.ROOT).contains(normalizedKeyword)) {
            matches.add(cb.not(cb.or(allZonePredicates.toArray(new Predicate[0]))));
        }

        if (matches.isEmpty()) {
            return cb.disjunction();
        }
        return cb.or(matches.toArray(new Predicate[0]));
    }

    private static Expression<String> buildBoundaryPaddedLocationExpression(Root<Item> root, CriteriaBuilder cb) {
        Expression<String> expr = cb.lower(cb.coalesce(root.get("location"), ""));
        for (String separator : PublicItemView.BOUNDARY_SEPARATORS) {
            expr = cb.function("REPLACE", String.class, expr, cb.literal(separator), cb.literal(" "));
        }
        return cb.concat(cb.concat(" ", expr), " ");
    }

    private static Predicate buildZoneMatchPredicate(CriteriaBuilder cb,
                                                     Expression<String> paddedLoc,
                                                     PublicItemView.CampusZone zone) {
        List<Predicate> termPredicates = new ArrayList<>();
        for (String term : zone.matchTerms()) {
            termPredicates.add(cb.like(paddedLoc, "% " + term + " %"));
        }
        return cb.or(termPredicates.toArray(new Predicate[0]));
    }
}
