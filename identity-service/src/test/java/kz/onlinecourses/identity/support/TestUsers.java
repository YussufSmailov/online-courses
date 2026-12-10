package kz.onlinecourses.identity.support;

import java.time.Instant;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.domain.User;
import org.springframework.test.util.ReflectionTestUtils;

public final class TestUsers {

    private static final Instant CREATED_AT = Instant.parse("2026-12-10T06:00:00Z");

    private TestUsers() {
    }

    public static User stored(long id, String email, Role role) {
        User user = User.register(email, "$2a$10$hash-that-must-never-leave-the-service", "Test User", role,
                CREATED_AT);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
