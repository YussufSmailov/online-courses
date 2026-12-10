package kz.onlinecourses.identity.support;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import kz.onlinecourses.common.security.JwtClaims;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

public final class TestJwt {

    public static final String SECRET = "test-secret-that-is-long-enough-for-hs256-signing";
    public static final String SECRET_PROPERTY = "security.jwt.secret=" + SECRET;
    public static final String ISSUER = "online-courses";

    private TestJwt() {
    }

    public static String bearer(long userId, String... roles) {
        return "Bearer " + sign(SECRET, userId, Instant.now().plus(Duration.ofHours(1)), roles);
    }

    public static String bearerExpired(long userId, String... roles) {
        return "Bearer " + sign(SECRET, userId, Instant.now().minus(Duration.ofHours(1)), roles);
    }

    public static String bearerSignedWithOtherKey(long userId, String... roles) {
        String otherSecret = "another-secret-that-is-also-long-enough-for-hs256";
        return "Bearer " + sign(otherSecret, userId, Instant.now().plus(Duration.ofHours(1)), roles);
    }

    private static String sign(String secret, long userId, Instant expiresAt, String... roles) {
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(userId))
                .issuedAt(expiresAt.minus(Duration.ofHours(1)))
                .expiresAt(expiresAt)
                .claim(JwtClaims.EMAIL, "user" + userId + "@example.com")
                .claim(JwtClaims.ROLES, List.of(roles))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
