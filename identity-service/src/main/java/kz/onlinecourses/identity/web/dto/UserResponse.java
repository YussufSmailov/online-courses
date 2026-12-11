package kz.onlinecourses.identity.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

public record UserResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "student@onlinecourses.kz") String email,
        @Schema(example = "Demo Student") String fullName,
        @Schema(example = "true") boolean enabled,
        @Schema(example = "2026-12-01T09:00:00Z") Instant createdAt,
        @Schema(example = "[\"STUDENT\"]") List<String> roles
) {
}
