package kz.onlinecourses.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import kz.onlinecourses.common.error.BusinessRuleException;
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

    @Test
    void lastActiveAdminCannotBeBlocked() {
        User admin = User.register("admin@example.com", "hash", "Admin", Role.ADMIN, NOW);

        assertThatThrownBy(() -> admin.block(1))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("The last active administrator cannot be blocked");
        assertThat(admin.isEnabled()).isTrue();
    }

    @Test
    void adminCanBeBlockedWhenAnotherActiveAdminExists() {
        User admin = User.register("admin@example.com", "hash", "Admin", Role.ADMIN, NOW);

        admin.block(2);

        assertThat(admin.isEnabled()).isFalse();
        assertThat(admin.isActiveAdmin()).isFalse();
    }

    @Test
    void lastActiveAdminCannotLoseAdminRole() {
        User admin = User.register("admin@example.com", "hash", "Admin", Role.ADMIN, NOW);

        assertThatThrownBy(() -> admin.changeRoles(Set.of(Role.TEACHER), 1))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("The last active administrator cannot lose the ADMIN role");
        assertThat(admin.getRoleNames()).containsExactly("ADMIN");
    }

    @Test
    void lastActiveAdminMayKeepAdminAndGetMoreRoles() {
        User admin = User.register("admin@example.com", "hash", "Admin", Role.ADMIN, NOW);

        admin.changeRoles(Set.of(Role.ADMIN, Role.TEACHER), 1);

        assertThat(admin.getRoleNames()).containsExactly("ADMIN", "TEACHER");
    }

    @Test
    void changeRolesReplacesTheWholeSet() {
        User user = User.register("a@example.com", "hash", "A", Role.STUDENT, NOW);

        user.changeRoles(Set.of(Role.TEACHER), 0);

        assertThat(user.getRoleNames()).containsExactly("TEACHER");
    }

    @Test
    void changeRolesRejectsEmptySet() {
        User user = User.register("a@example.com", "hash", "A", Role.STUDENT, NOW);

        assertThatThrownBy(() -> user.changeRoles(Set.of(), 0))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void blockingNonAdminDoesNotDependOnAdminCount() {
        User user = User.register("a@example.com", "hash", "A", Role.STUDENT, NOW);

        user.block(0);
        user.block(0);

        assertThat(user.isEnabled()).isFalse();
    }
}
