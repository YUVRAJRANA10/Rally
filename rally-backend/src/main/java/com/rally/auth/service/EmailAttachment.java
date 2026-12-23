package com.rally.auth.service;

public record EmailAttachment(
        String filename,
        String base64Content
) {
}
