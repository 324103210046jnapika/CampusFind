package com.campusfind.service;

import com.campusfind.entity.Item;
import com.campusfind.exception.EmailDeliveryException;

/**
 * Service responsible for dispatching automated, secure notification emails
 * to campus students and staff regarding lost and found property reports.
 */
public interface EmailService {

    /**
     * Sends an explainable possible-match notification email to the student owner of a LOST report.
     *
     * @param lostItem  the lost item report whose owner is to be notified (must not be null, must be LOST)
     * @param foundItem the potentially matching found item (optional; may be null if directly contacting regarding lost item)
     * @throws EmailDeliveryException if owner email is missing, duplicate submission occurs, or SMTP delivery fails
     */
    void sendPossibleMatchNotification(Item lostItem, Item foundItem) throws EmailDeliveryException;

    /**
     * Formats a masked email address for safe logging and UI display (e.g. j***4@gmail.com).
     *
     * @param email the raw email address
     * @return masked email representation, or empty string if null
     */
    String maskEmail(String email);
}
