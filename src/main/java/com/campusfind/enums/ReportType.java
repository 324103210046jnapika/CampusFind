package com.campusfind.enums;

/**
 * Distinguishes whether an item was reported lost by a claimant
 * or reported found by a custodian or finder.
 */
public enum ReportType {
    LOST("Lost Item"),
    FOUND("Found Item");

    private final String displayName;

    ReportType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
