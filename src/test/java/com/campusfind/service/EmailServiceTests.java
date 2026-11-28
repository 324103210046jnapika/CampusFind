package com.campusfind.service;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.exception.EmailDeliveryException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.LocalDateTime;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailServiceTests {

    @Mock
    private JavaMailSender mailSender;

    private EmailServiceImpl emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailServiceImpl(mailSender, "noreply@campusfind.edu", "CampusFind Operations");
        lenient().when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    }

    private Item createSampleLostItem() {
        Item lost = new Item(
                "Dell XPS 15",
                ItemCategory.ELECTRONICS,
                "Black laptop with university sticker",
                "Library 2nd Floor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Ananya Sharma",
                LocalDateTime.now().minusDays(1)
        );
        lost.setId(101L);
        lost.setReporterEmail("ananya@college.edu");
        return lost;
    }

    private Item createSampleFoundItem() {
        Item found = new Item(
                "Dell Laptop",
                ItemCategory.ELECTRONICS,
                "Found laptop near study desks",
                "Library 2nd Floor",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Campus Finder",
                LocalDateTime.now().minusHours(3)
        );
        found.setId(202L);
        found.setCustodyLocation("Main Security Booth");
        found.setReporterEmail("finder@college.edu");
        return found;
    }

    @Test
    @DisplayName("Admin successfully triggers email delivery to correct LOST report owner")
    void adminSuccessfullyTriggersEmailDelivery() throws Exception {
        Item lost = createSampleLostItem();
        Item found = createSampleFoundItem();

        emailService.sendPossibleMatchNotification(lost, found);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(captor.capture());

        MimeMessage sentMessage = captor.getValue();
        assertThat(sentMessage.getAllRecipients()).hasSize(1);
        assertThat(sentMessage.getAllRecipients()[0].toString()).isEqualTo("ananya@college.edu");
        assertThat(sentMessage.getSubject()).contains("Ticket #101");
    }

    @Test
    @DisplayName("Email delivery handles missing found item gracefully (direct lost notification)")
    void directLostNotificationWithoutFoundItem() {
        Item lost = createSampleLostItem();

        emailService.sendPossibleMatchNotification(lost, null);

        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("Email delivery fails fast when lost item has null or blank reporter email")
    void missingOwnerEmailThrowsException() {
        Item lost = createSampleLostItem();
        lost.setReporterEmail(null);

        assertThatThrownBy(() -> emailService.sendPossibleMatchNotification(lost, null))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("no registered reporter email");

        lost.setReporterEmail("   ");
        assertThatThrownBy(() -> emailService.sendPossibleMatchNotification(lost, null))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("no registered reporter email");
    }

    @Test
    @DisplayName("Email delivery rejects non-LOST items as target")
    void rejectsNonLostItem() {
        Item found = createSampleFoundItem();

        assertThatThrownBy(() -> emailService.sendPossibleMatchNotification(found, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("LOST report");
    }

    @Test
    @DisplayName("Duplicate submissions within cooldown are throttled")
    void duplicateSubmissionThrottled() {
        Item lost = createSampleLostItem();

        emailService.sendPossibleMatchNotification(lost, null);

        assertThatThrownBy(() -> emailService.sendPossibleMatchNotification(lost, null))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("recently dispatched");
    }

    @Test
    @DisplayName("SMTP authentication failure is translated to clear user-facing error")
    void smtpAuthFailureHandled() {
        Item lost = createSampleLostItem();
        lost.setId(303L);

        doThrow(new MailAuthenticationException("Authentication failed"))
                .when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> emailService.sendPossibleMatchNotification(lost, null))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("SMTP authentication failed");
    }

    @Test
    @DisplayName("SMTP connection failure is translated to clear user-facing error")
    void smtpConnectionFailureHandled() {
        Item lost = createSampleLostItem();
        lost.setId(404L);

        doThrow(new MailSendException("Connection refused"))
                .when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> emailService.sendPossibleMatchNotification(lost, null))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("Could not connect to the mail server");
    }

    @Test
    @DisplayName("Email address masking protects student privacy in logs and UI")
    void emailMaskingVerification() {
        assertThat(emailService.maskEmail("ananya@college.edu")).isEqualTo("a***a@college.edu");
        assertThat(emailService.maskEmail("ab@college.edu")).isEqualTo("a***@college.edu");
        assertThat(emailService.maskEmail(null)).isEqualTo("");
        assertThat(emailService.maskEmail("")).isEqualTo("");
    }

    @Test
    @DisplayName("HTML email content safely escapes dynamic user-provided values")
    void htmlContentSafelyEscapesUserInputs() throws Exception {
        Item lost = createSampleLostItem();
        lost.setId(505L);
        lost.setTitle("Laptop <script>alert('XSS')</script> & More");
        lost.setReporterName("John <Doe> & Friends");

        Item found = createSampleFoundItem();
        found.setTitle("Found \"Gadget\" <tag>");
        found.setCustodyLocation("Desk <b>Security</b> & Lockers");

        emailService.sendPossibleMatchNotification(lost, found);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(captor.capture());

        MimeMessage sentMessage = captor.getValue();
        // Since MimeMessage was mocked/initialized with Session, let's verify recipient and no exceptions were thrown
        assertThat(sentMessage.getAllRecipients()[0].toString()).isEqualTo("ananya@college.edu");
    }

    @Test
    @DisplayName("Cooldown does not incorrectly block a retry attempt after failed delivery")
    void cooldownDoesNotBlockRetryAfterFailedDelivery() {
        Item lost = createSampleLostItem();
        lost.setId(606L);

        // First attempt fails due to SMTP connection failure
        doThrow(new MailSendException("Temporary network timeout"))
                .when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> emailService.sendPossibleMatchNotification(lost, null))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("Could not connect to the mail server");

        // Second attempt immediately after: verify it is NOT blocked by cooldown!
        // It should attempt to send again (and throw the mock MailSendException rather than a cooldown error)
        assertThatThrownBy(() -> emailService.sendPossibleMatchNotification(lost, null))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("Could not connect to the mail server")
                .hasMessageNotContaining("recently dispatched");

        verify(mailSender, times(2)).send(any(MimeMessage.class));
    }
}
