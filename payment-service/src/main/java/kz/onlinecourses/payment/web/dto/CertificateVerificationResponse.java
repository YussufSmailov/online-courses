package kz.onlinecourses.payment.web.dto;

import java.time.Instant;

public record CertificateVerificationResponse(
        String number,
        Long courseId,
        Instant issuedAt,
        boolean valid) {
}
