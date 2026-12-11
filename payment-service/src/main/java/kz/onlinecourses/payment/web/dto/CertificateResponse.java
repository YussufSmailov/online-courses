package kz.onlinecourses.payment.web.dto;

import java.time.Instant;

public record CertificateResponse(
        Long id,
        String number,
        Long enrollmentId,
        Long studentId,
        Long courseId,
        Instant issuedAt) {
}
