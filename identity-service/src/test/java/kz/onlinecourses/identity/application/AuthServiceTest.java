package kz.onlinecourses.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:00Z");

    @Mock
    private UserRepository users;

    @Mock
    private JwtService jwtService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(users, passwordEncoder, jwtService, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void registerRejectsTakenEmail() {
        when(users.existsByEmail("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register("Taken@Example.com", "password123", "Taken"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("taken@example.com");
        verify(users, never()).save(any());
    }

    @Test
    void registerStoresBcryptHashInsteadOfRawPassword() {
        when(users.existsByEmail("new@example.com")).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.register("new@example.com", "password123", "New User");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        String hash = saved.getValue().getPasswordHash();
        assertThat(hash).isNotEqualTo("password123").startsWith("$2a$");
        assertThat(passwordEncoder.matches("password123", hash)).isTrue();
        assertThat(passwordEncoder.matches("wrong-password", hash)).isFalse();
    }

    @Test
    void registerGivesStudentRole() {
        when(users.existsByEmail("new@example.com")).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User user = authService.register("new@example.com", "password123", "New User");

        assertThat(user.getRoleNames()).containsExactly("STUDENT");
        assertThat(user.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void loginIssuesTokenForCorrectPassword() {
        User user = User.register("student@example.com", passwordEncoder.encode("password123"), "S",
                Role.STUDENT, NOW);
        IssuedToken token = new IssuedToken("token", 3600);
        when(users.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(jwtService.issue(user)).thenReturn(token);

        assertThat(authService.login("Student@Example.com", "password123")).isEqualTo(token);
    }

    @Test
    void loginRejectsWrongPassword() {
        User user = User.register("student@example.com", passwordEncoder.encode("password123"), "S",
                Role.STUDENT, NOW);
        when(users.findByEmail("student@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login("student@example.com", "wrong-password"))
                .isInstanceOf(BadCredentialsException.class);
        verify(jwtService, never()).issue(any());
    }

    @Test
    void loginRejectsUnknownEmailWithTheSameError() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login("nobody@example.com", "password123"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void loginRejectsBlockedUserEvenWithCorrectPassword() {
        User user = User.register("student@example.com", passwordEncoder.encode("password123"), "S",
                Role.STUDENT, NOW);
        user.block(0);
        when(users.findByEmail("student@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login("student@example.com", "password123"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");
        verify(jwtService, never()).issue(any());
    }
}
