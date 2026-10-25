package com.campusfind.enums;

/**
 * Lifecycle states of lost and found items.
 */
public enum ItemStatus {
    REPORTED_LOST("Reported Lost", ReportType.LOST),
    REPORTED_FOUND("Reported Found", ReportType.FOUND),
    POTENTIALLY_FOUND("Potentially Found", ReportType.LOST),
    CLAIMED("Claimed (Under Verification)", ReportType.FOUND),
    VERIFYING_OWNERSHIP("Verifying Ownership", null),
    RETURNED("Returned to Owner", null),
    CANCELLED("Report Cancelled", ReportType.LOST),
    UNCLAIMED_DISPOSED("Disposed / Donated", ReportType.FOUND);

    private final String displayName;
    private final ReportType applicableType;

    ItemStatus(String displayName, ReportType applicableType) {
        this.displayName = displayName;
        this.applicableType = applicableType;
    }

    public String getDisplayName() {
        return displayName;
    }

    public ReportType getApplicableType() {
        return applicableType;
    }

    public boolean isTerminal() {
        return this == RETURNED || this == CANCELLED || this == UNCLAIMED_DISPOSED;
    }
}
