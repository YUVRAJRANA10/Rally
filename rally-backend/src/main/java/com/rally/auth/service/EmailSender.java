package com.rally.auth.service;

import java.util.List;

public interface EmailSender {

    boolean isConfigured();

    void sendEmail(String toEmail, String subject, String textBody, String htmlBody);

    default void sendEmail(
            String toEmail,
            String subject,
            String textBody,
            String htmlBody,
            List<EmailAttachment> attachments) {
        sendEmail(toEmail, subject, textBody, htmlBody);
    }
}
