package kz.onlinecourses.identity.web.dto;

import java.time.Instant;
import java.util.List;

public record UserResponse(
        Long id,
        String email,
        String fullName,
        boolean enabled,
        Instant createdAt,
        List<String> roles
) {
}
