package com.campusfind.exception;

import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;

/**
 * Thrown when an illegal lifecycle status transition is attempted on an item.
 */
public class InvalidStatusTransitionException extends RuntimeException {

    private final ItemStatus currentStatus;
    private final ItemStatus attemptedStatus;
    private final ReportType reportType;

    public InvalidStatusTransitionException(String message,
                                            ItemStatus currentStatus,
                                            ItemStatus attemptedStatus,
                                            ReportType reportType) {
        super(message);
        this.currentStatus = currentStatus;
        this.attemptedStatus = attemptedStatus;
        this.reportType = reportType;
    }

    public ItemStatus getCurrentStatus() {
        return currentStatus;
    }

    public ItemStatus getAttemptedStatus() {
        return attemptedStatus;
    }

    public ReportType getReportType() {
        return reportType;
    }
}
