package com.rally.auth.service;

public interface EmailSender {

    boolean isConfigured();

    void sendEmail(String toEmail, String subject, String textBody, String htmlBody);
}
