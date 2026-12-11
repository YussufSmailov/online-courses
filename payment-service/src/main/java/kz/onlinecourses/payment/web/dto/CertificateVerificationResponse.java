package kz.onlinecourses.payment.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record CertificateVerificationResponse(
        @Schema(example = "OC-2026-000003") String number,
        @Schema(example = "3") Long courseId,
        @Schema(example = "2026-11-20T18:00:01Z") Instant issuedAt,
        @Schema(example = "true") boolean valid) {
}
