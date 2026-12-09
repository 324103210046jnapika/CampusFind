package com.campusfind.dto;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Privacy-filtered public projection of an {@link Item} for anonymous visitors
 * and non-owner students. User-entered free-text fields (such as raw titles,
 * exact locations, descriptions, and identities) and exact incident times are
 * never copied into this DTO; only approved enums, date-only values, and
 * generalized campus areas are exposed.
 */
public record PublicItemView(
        Long id,
        String title,
        ItemCategory category,
        String location,
        LocalDate eventDate,
        ReportType reportType,
        ItemStatus status,
        String safeSummary
) {

    public static final String DEFAULT_CAMPUS_AREA = "Campus Grounds";

    /**
     * Delimiters treated as word boundaries when matching approved campus zone terms.
     * Shared with {@link com.campusfind.repository.ItemSpecification} so public projection
     * and public keyword search follow the exact same classification policy.
     */
    public static final List<String> BOUNDARY_SEPARATORS = List.of(
            ",", ".", "-", "/", "(", ")", "#", ":", ";", "\t", "\r", "\n"
    );

    /**
     * Canonical public campus zone mapping raw facility strings into static,
     * non-identifying general campus area names without micro-location details.
     */
    public record CampusZone(String publicLabel, List<String> matchTerms) {}

    private static final List<CampusZone> APPROVED_CAMPUS_ZONES = List.of(
            new CampusZone("Library Area", List.of("library", "reading hall")),
            new CampusZone("Academic & Lab Area", List.of(
                    "academic block", "academic building", "academic",
                    "lecture hall", "lecture", "seminar hall", "seminar",
                    "classroom", "science lab", "computer lab", "cse lab", "cs lab", "lab",
                    "science building", "science", "engineering", "auditorium", "department"
            )),
            new CampusZone("Cafeteria & Student Union", List.of(
                    "cafeteria", "food court", "canteen", "student union", "mess", "dining hall", "dining"
            )),
            new CampusZone("Hostel & Residential Area", List.of("hostel", "dormitory", "dorm", "residence")),
            new CampusZone("Sports & Recreation Area", List.of(
                    "sports ground", "sports complex", "sports", "gymnasium", "gym",
                    "stadium", "basketball court", "tennis court", "badminton court", "playground"
            )),
            new CampusZone("Administration & Campus Entrance", List.of(
                    "main gate", "security gate", "gate", "security",
                    "reception", "admin block", "administration", "admin", "office"
            ))
    );

    /**
     * Returns the immutable list of approved general campus zones.
     */
    public static List<CampusZone> getApprovedCampusZones() {
        return APPROVED_CAMPUS_ZONES;
    }

    /**
     * Projects an {@link Item} into a restricted public view using only safe generic
     * titles, generalized campus areas, and approved enum attributes.
     */
    public static PublicItemView from(Item item) {
        if (item == null) {
            return null;
        }
        return new PublicItemView(
                item.getId(),
                buildPublicTitle(item),
                item.getCategory(),
                generalizeLocation(item.getLocation()),
                item.getDateEvent() != null ? item.getDateEvent().toLocalDate() : null,
                item.getReportType(),
                item.getStatus(),
                buildSafeSummary(item)
        );
    }

    /**
     * Builds a safe generic title strictly from approved enum fields using ASCII
     * punctuation, never echoing untrusted user-entered item titles.
     */
    public static String buildPublicTitle(Item item) {
        String typeLabel = (item != null && item.getReportType() != null)
                ? item.getReportType().getDisplayName()
                : "Reported Item";
        String categoryLabel = (item != null && item.getCategory() != null)
                ? item.getCategory().getDisplayName()
                : "General";
        return typeLabel + " - " + categoryLabel;
    }

    /**
     * Maps raw user-entered locations to a closed set of generalized campus area
     * constants using explicit word-boundary and phrase matching, ensuring building
     * numbers, room numbers, counters, and exact pickup points are never exposed.
     */
    public static String generalizeLocation(String rawLocation) {
        if (rawLocation == null || rawLocation.isBlank()) {
            return DEFAULT_CAMPUS_AREA;
        }
        String padded = normalizeForBoundaryMatch(rawLocation);
        for (CampusZone zone : APPROVED_CAMPUS_ZONES) {
            for (String term : zone.matchTerms()) {
                if (padded.contains(" " + term + " ")) {
                    return zone.publicLabel();
                }
            }
        }
        return DEFAULT_CAMPUS_AREA;
    }

    static String normalizeForBoundaryMatch(String rawLocation) {
        String normalized = rawLocation.toLowerCase(Locale.ROOT);
        for (String separator : BOUNDARY_SEPARATORS) {
            normalized = normalized.replace(separator, " ");
        }
        return " " + normalized + " ";
    }

    /**
     * Builds a non-sensitive summary solely from approved enum fields and generalized
     * campus zones, excluding user-entered titles, exact locations, descriptions,
     * distinguishing marks, custody points, and reporter identities.
     */
    public static String buildSafeSummary(Item item) {
        String typeLabel = (item != null && item.getReportType() != null)
                ? item.getReportType().getDisplayName()
                : "Reported Item";
        String categoryLabel = (item != null && item.getCategory() != null)
                ? item.getCategory().getDisplayName()
                : "General";
        String generalizedArea = generalizeLocation(item != null ? item.getLocation() : null);
        return String.format(
                "%s (%s) reported in %s. Full title, exact location, description, and contact details are restricted to the verified owner and campus administrators.",
                typeLabel, categoryLabel, generalizedArea
        );
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public String getLocation() {
        return location;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public ReportType getReportType() {
        return reportType;
    }

    public ItemStatus getStatus() {
        return status;
    }

    public String getSafeSummary() {
        return safeSummary;
    }
}
