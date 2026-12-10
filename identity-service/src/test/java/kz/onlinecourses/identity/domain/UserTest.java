package kz.onlinecourses.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:00Z");

    @Test
    void registerNormalizesEmailAndGrantsRole() {
        User user = User.register("  Alice@Example.COM ", "hash", " Alice ", Role.STUDENT, NOW);

        assertThat(user.getEmail()).isEqualTo("alice@example.com");
        assertThat(user.getFullName()).isEqualTo("Alice");
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.getCreatedAt()).isEqualTo(NOW);
        assertThat(user.getRoleNames()).containsExactly("STUDENT");
    }

    @Test
    void grantingTheSameRoleTwiceKeepsOneRole() {
        User user = User.register("a@example.com", "hash", "A", Role.TEACHER, NOW);

        user.grant(Role.TEACHER);
        user.grant(Role.ADMIN);

        assertThat(user.getRoleNames()).containsExactly("ADMIN", "TEACHER");
    }

    @Test
    void registerRejectsBlankEmail() {
        assertThatThrownBy(() -> User.register(" ", "hash", "A", Role.STUDENT, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
