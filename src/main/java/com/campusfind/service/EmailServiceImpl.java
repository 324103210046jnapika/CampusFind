package com.campusfind.service;

import com.campusfind.entity.Item;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.EmailDeliveryException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Production implementation of EmailService handling SMTP delivery,
 * MIME multipart formatting, dynamic content escaping, and duplicate throttling.
 *
 * <p><strong>Concurrency &amp; Throttling Architecture:</strong>
 * An in-memory cooldown (60 seconds) is maintained per lost item report to prevent duplicate
 * notification dispatches. Simultaneous concurrent requests for the same report are blocked via
 * an atomic in-progress registry. Cooldown timestamps are recorded strictly after successful SMTP
 * transmission; failed deliveries do not block subsequent retry attempts.
 *
 * <p><strong>Instance Limitation Note:</strong>
 * The in-memory cooldown state resets upon application restart and is scoped to the local JVM
 * instance. It is not shared across multi-instance clustered deployments. This is an intentional
 * lightweight design to avoid unnecessary database schema changes or distributed caching overhead.
 */
@Service
public class EmailServiceImpl implements EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailServiceImpl.class);
    private static final long DUPLICATE_COOLDOWN_SECONDS = 60L;

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String fromName;

    // In-memory throttling map to prevent rapid duplicate email dispatches per item (key: lostItemId)
    private final ConcurrentMap<Long, Instant> lastSentTimestamps = new ConcurrentHashMap<>();

    // In-progress registry to prevent concurrent simultaneous requests for the same item from bypassing cooldown
    private final ConcurrentMap<Long, Boolean> dispatchesInProgress = new ConcurrentHashMap<>();

    public EmailServiceImpl(JavaMailSender mailSender,
                            @Value("${app.mail.from-address:noreply@campusfind.edu}") String fromAddress,
                            @Value("${app.mail.from-name:CampusFind Operations}") String fromName) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.fromName = fromName;
    }

    @Override
    public void sendPossibleMatchNotification(Item lostItem, Item foundItem) throws EmailDeliveryException {
        if (lostItem == null) {
            throw new IllegalArgumentException("Target lost item cannot be null");
        }
        if (lostItem.getReportType() != ReportType.LOST) {
            throw new IllegalArgumentException("Target notification item must be a LOST report");
        }

        String recipient = lostItem.getEffectiveReporterEmail();
        if (recipient == null || recipient.isBlank()) {
            throw new EmailDeliveryException(
                    "Unable to send notification: Lost item (Ticket #" + (lostItem.getId() != null ? lostItem.getId() : "N/A") +
                            ") has no registered reporter email address on file."
            );
        }

        Long lostId = lostItem.getId();
        if (lostId != null) {
            // Check existing cooldown
            Instant previous = lastSentTimestamps.get(lostId);
            if (previous != null) {
                long elapsed = Duration.between(previous, Instant.now()).toSeconds();
                if (elapsed < DUPLICATE_COOLDOWN_SECONDS) {
                    long remaining = DUPLICATE_COOLDOWN_SECONDS - elapsed;
                    throw new EmailDeliveryException(
                            "A notification was recently dispatched for Ticket #" + lostId +
                                    ". Please wait " + remaining + " seconds before sending another."
                    );
                }
            }

            // Atomically acquire in-progress lock to prevent simultaneous concurrent dispatches
            if (dispatchesInProgress.putIfAbsent(lostId, Boolean.TRUE) != null) {
                throw new EmailDeliveryException(
                        "A notification dispatch is currently in progress for Ticket #" + lostId + ". Please wait."
                );
            }
        }

        String recipientTrimmed = recipient.trim();
        String maskedRecipient = maskEmail(recipientTrimmed);

        try {
            // Re-check cooldown after lock acquisition in case a concurrent dispatch just succeeded
            if (lostId != null) {
                Instant previous = lastSentTimestamps.get(lostId);
                if (previous != null) {
                    long elapsed = Duration.between(previous, Instant.now()).toSeconds();
                    if (elapsed < DUPLICATE_COOLDOWN_SECONDS) {
                        long remaining = DUPLICATE_COOLDOWN_SECONDS - elapsed;
                        throw new EmailDeliveryException(
                                "A notification was recently dispatched for Ticket #" + lostId +
                                        ". Please wait " + remaining + " seconds before sending another."
                        );
                    }
                }
            }

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());

            helper.setFrom(new InternetAddress(fromAddress, fromName));
            helper.setTo(recipientTrimmed);

            String lostIdStr = (lostId != null) ? lostId.toString() : "N/A";
            helper.setSubject("CampusFind Notification: Possible Match for Your Lost Item (Ticket #" + lostIdStr + ")");

            String plainText = buildPlainTextBody(lostItem, foundItem);
            String html = buildHtmlBody(lostItem, foundItem);

            helper.setText(plainText, html);

            mailSender.send(mimeMessage);

            // Record cooldown timestamp strictly after successful SMTP delivery
            if (lostId != null) {
                lastSentTimestamps.put(lostId, Instant.now());
            }

            logger.info("Successfully dispatched owner match notification for lost report #{} to recipient: {}",
                    lostIdStr, maskedRecipient);

        } catch (EmailDeliveryException ex) {
            throw ex;
        } catch (MailAuthenticationException ex) {
            logger.error("SMTP authentication failure while delivering to {}: {}", maskedRecipient, ex.getMessage());
            throw new EmailDeliveryException("SMTP authentication failed. Please verify mail server credentials in application configuration.", ex);
        } catch (MailSendException ex) {
            logger.error("SMTP transport connection failure while delivering to {}: {}", maskedRecipient, ex.getMessage());
            throw new EmailDeliveryException("Could not connect to the mail server. Please check SMTP host, port, and network availability.", ex);
        } catch (MailException ex) {
            logger.error("General mail service error while delivering to {}: {}", maskedRecipient, ex.getMessage());
            throw new EmailDeliveryException("Mail delivery failed: " + ex.getMessage(), ex);
        } catch (Exception ex) {
            logger.error("Unexpected error constructing or sending mail for lost report #{}: {}", lostId, ex.getMessage());
            throw new EmailDeliveryException("Unexpected failure during notification dispatch: " + ex.getMessage(), ex);
        } finally {
            if (lostId != null) {
                dispatchesInProgress.remove(lostId);
            }
        }
    }

    @Override
    public String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "";
        }
        String trimmed = email.trim();
        int atIndex = trimmed.indexOf('@');
        if (atIndex <= 1) {
            return trimmed;
        }
        String username = trimmed.substring(0, atIndex);
        String domain = trimmed.substring(atIndex + 1);

        String maskedUsername;
        if (username.length() <= 2) {
            maskedUsername = username.charAt(0) + "***";
        } else {
            maskedUsername = username.charAt(0) + "***" + username.charAt(username.length() - 1);
        }
        return maskedUsername + "@" + domain;
    }

    private String buildPlainTextBody(Item lostItem, Item foundItem) {
        String ownerName = (lostItem.getReporterName() != null && !lostItem.getReporterName().isBlank())
                ? lostItem.getReporterName().trim()
                : "Student";
        String lostIdStr = (lostItem.getId() != null) ? lostItem.getId().toString() : "N/A";

        StringBuilder sb = new StringBuilder();
        sb.append("-------------------------------------------------------------\n");
        sb.append("             CampusFind Recovery Operations Notice           \n");
        sb.append("-------------------------------------------------------------\n\n");
        sb.append("Dear ").append(ownerName).append(",\n\n");
        sb.append("A possible match has been identified on CampusFind for your reported lost property:\n\n");
        sb.append("- Lost Property: \"").append(lostItem.getTitle()).append("\"\n");
        sb.append("- Ticket Number: #").append(lostIdStr).append("\n");
        if (lostItem.getCategory() != null) {
            sb.append("- Category: ").append(lostItem.getCategory().getDisplayName()).append("\n");
        }
        sb.append("\n");

        if (foundItem != null) {
            String foundIdStr = (foundItem.getId() != null) ? foundItem.getId().toString() : "N/A";
            sb.append("- Matching Turn-in: \"").append(foundItem.getTitle()).append("\" (Ticket #").append(foundIdStr).append(")\n");
            if (foundItem.getCustodyLocation() != null && !foundItem.getCustodyLocation().isBlank()) {
                sb.append("- Physical Custody Location: ").append(foundItem.getCustodyLocation()).append("\n");
            } else if (foundItem.getLocation() != null && !foundItem.getLocation().isBlank()) {
                sb.append("- Handed In At: ").append(foundItem.getLocation()).append("\n");
            }
            sb.append("\n");
        }

        sb.append("What to do next:\n");
        sb.append("1. Log in to CampusFind to review report updates.\n");
        sb.append("2. Visit the campus custody desk or contact administration with your valid Student ID Card to verify ownership and claim your item.\n\n");
        sb.append("Security Advisory: Campus administrators will NEVER ask for passwords, fees, or PINs. All verifications are performed in person.\n\n");
        sb.append("Regards,\n");
        sb.append("Campus Lost & Found Operations Team\n");
        sb.append("Campus Recovery Administration\n");
        return sb.toString();
    }

    private String buildHtmlBody(Item lostItem, Item foundItem) {
        String ownerName = (lostItem.getReporterName() != null && !lostItem.getReporterName().isBlank())
                ? lostItem.getReporterName().trim()
                : "Student";
        String lostIdStr = (lostItem.getId() != null) ? lostItem.getId().toString() : "N/A";

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html><head><meta charset='UTF-8'>");
        sb.append("<style>");
        sb.append("body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; line-height: 1.6; color: #1e293b; background-color: #f8fafc; margin: 0; padding: 24px; }");
        sb.append(".container { max-width: 600px; margin: 0 auto; background: #ffffff; border-radius: 12px; border: 1px solid #e2e8f0; overflow: hidden; box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.05); }");
        sb.append(".header { background: #0f172a; padding: 24px; color: #ffffff; text-align: center; }");
        sb.append(".header h2 { margin: 0; font-size: 20px; font-weight: 700; letter-spacing: -0.025em; }");
        sb.append(".header p { margin: 4px 0 0 0; font-size: 13px; color: #94a3b8; }");
        sb.append(".content { padding: 32px 24px; }");
        sb.append(".card { background: #f1f5f9; border-radius: 8px; border: 1px solid #cbd5e1; padding: 16px; margin: 20px 0; }");
        sb.append(".card-found { background: #f0fdfa; border: 1px solid #99f6e4; }");
        sb.append(".badge { display: inline-block; padding: 3px 8px; font-size: 11px; font-weight: 700; border-radius: 4px; text-transform: uppercase; }");
        sb.append(".badge-lost { background: #fee2e2; color: #991b1b; }");
        sb.append(".badge-found { background: #ccfbf1; color: #115e59; }");
        sb.append(".steps { background: #f8fafc; border-left: 4px solid #0284c7; padding: 12px 16px; margin: 20px 0; }");
        sb.append(".footer { background: #f8fafc; padding: 20px; font-size: 12px; color: #64748b; text-align: center; border-top: 1px solid #e2e8f0; }");
        sb.append("</style></head><body>");

        sb.append("<div class='container'>");
        sb.append("<div class='header'>");
        sb.append("<h2>CampusFind Recovery Operations</h2>");
        sb.append("<p>Official Notification Service &bull; Campus Lost &amp; Found</p>");
        sb.append("</div>");

        sb.append("<div class='content'>");
        sb.append("<h3 style='margin-top: 0; color: #0f172a;'>Possible Match for Your Lost Property</h3>");
        sb.append("<p>Dear <strong>").append(escapeHtml(ownerName)).append("</strong>,</p>");
        sb.append("<p>The campus property correlation system has identified a potential match for your reported lost item.</p>");

        sb.append("<div class='card'>");
        sb.append("<span class='badge badge-lost'>Your Lost Report</span>");
        sb.append("<h4 style='margin: 8px 0 4px 0; color: #0f172a;'>").append(escapeHtml(lostItem.getTitle())).append("</h4>");
        sb.append("<p style='margin: 0; font-size: 13px; color: #475569;'>Ticket Reference: <strong>#").append(lostIdStr).append("</strong>");
        if (lostItem.getCategory() != null) {
            sb.append(" &bull; Category: <strong>").append(escapeHtml(lostItem.getCategory().getDisplayName())).append("</strong>");
        }
        sb.append("</p></div>");

        if (foundItem != null) {
            String foundIdStr = (foundItem.getId() != null) ? foundItem.getId().toString() : "N/A";
            sb.append("<div class='card card-found'>");
            sb.append("<span class='badge badge-found'>Potential Matching Turn-In</span>");
            sb.append("<h4 style='margin: 8px 0 4px 0; color: #134e4a;'>").append(escapeHtml(foundItem.getTitle())).append("</h4>");
            sb.append("<p style='margin: 0; font-size: 13px; color: #115e59;'>Turn-in Reference: <strong>#").append(foundIdStr).append("</strong>");
            if (foundItem.getCustodyLocation() != null && !foundItem.getCustodyLocation().isBlank()) {
                sb.append("<br>Physical Custody Desk: <strong>").append(escapeHtml(foundItem.getCustodyLocation())).append("</strong>");
            }
            sb.append("</p></div>");
        }

        sb.append("<div class='steps'>");
        sb.append("<h4 style='margin: 0 0 8px 0; font-size: 14px; color: #0369a1;'>Next Steps for Recovery:</h4>");
        sb.append("<ol style='margin: 0; padding-left: 20px; font-size: 13px; color: #334155;'>");
        sb.append("<li>Log in to your CampusFind account to check matching report notes.</li>");
        sb.append("<li>Visit the designated campus custody desk with your <strong>College Student ID Card</strong>.</li>");
        sb.append("<li>Administrative staff will verify identifying features and record the secure handover.</li>");
        sb.append("</ol></div>");

        sb.append("<p style='font-size: 12px; color: #64748b; margin-top: 24px; padding-top: 16px; border-top: 1px dashed #cbd5e1;'>");
        sb.append("<strong>Security Reminder:</strong> Campus administrators will never solicit fees, passwords, or PINs. Do not share sensitive personal information over email.");
        sb.append("</p>");
        sb.append("</div>");

        sb.append("<div class='footer'>");
        sb.append("&copy; CampusFind Operations &bull; University Lost &amp; Found Recovery Platform<br>");
        sb.append("This is an automated system notification. Please do not reply directly to this email address.");
        sb.append("</div>");
        sb.append("</div></body></html>");

        return sb.toString();
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return HtmlUtils.htmlEscape(input.trim());
    }
}
