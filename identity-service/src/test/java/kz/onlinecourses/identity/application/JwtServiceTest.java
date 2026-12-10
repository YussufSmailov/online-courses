package kz.onlinecourses.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import kz.onlinecourses.common.security.JwtProperties;
import kz.onlinecourses.common.security.JwtSecurityAutoConfiguration;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class JwtServiceTest {

    private static final String SECRET = "test-secret-that-is-long-enough-for-hs256-signing";

    private final JwtSecurityAutoConfiguration securityConfiguration = new JwtSecurityAutoConfiguration();
    private final JwtProperties properties = new JwtProperties(SECRET, Duration.ofHours(1), "online-courses");
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    private JwtService jwtService;
    private User user;

    @BeforeEach
    void setUp() {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(properties.secretKey()));
        jwtService = new JwtService(encoder, properties, Clock.fixed(now, ZoneOffset.UTC));
        user = User.register("teacher@example.com", "hash", "Teacher", Role.TEACHER, now);
        user.grant(Role.ADMIN);
        ReflectionTestUtils.setField(user, "id", 42L);
    }

    @Test
    void tokenContainsExpectedClaims() {
        IssuedToken issued = jwtService.issue(user);

        Jwt jwt = securityConfiguration.jwtDecoder(properties).decode(issued.accessToken());

        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("online-courses");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("teacher@example.com");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ADMIN", "TEACHER");
        assertThat(jwt.getIssuedAt()).isEqualTo(now);
        assertThat(jwt.getExpiresAt()).isEqualTo(now.plus(Duration.ofHours(1)));
        assertThat(issued.expiresInSeconds()).isEqualTo(3600);
    }

    @Test
    void tokenDoesNotContainPassword() {
        IssuedToken issued = jwtService.issue(user);

        Jwt jwt = securityConfiguration.jwtDecoder(properties).decode(issued.accessToken());

        assertThat(jwt.getClaims()).doesNotContainKeys("password", "passwordHash");
    }

    @Test
    void rolesBecomeSpringAuthorities() {
        Jwt jwt = securityConfiguration.jwtDecoder(properties).decode(jwtService.issue(user).accessToken());

        var authentication = securityConfiguration.jwtAuthenticationConverter().convert(jwt);

        assertThat(authentication.getName()).isEqualTo("42");
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_TEACHER");
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = jwtService.issue(user).accessToken();
        JwtProperties otherKey = new JwtProperties("another-secret-that-is-long-enough-for-hs256", Duration.ofHours(1),
                "online-courses");
        JwtDecoder decoder = securityConfiguration.jwtDecoder(otherKey);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretIsRejectedAtStartup() {
        assertThatThrownBy(() -> new JwtProperties("too-short", Duration.ofHours(1), "online-courses"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
