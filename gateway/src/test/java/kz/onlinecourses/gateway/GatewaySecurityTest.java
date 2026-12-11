package kz.onlinecourses.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import kz.onlinecourses.common.security.JwtProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GatewaySecurityTest {

    private static final AtomicReference<String> lastDownstreamPath = new AtomicReference<>();
    private static final AtomicReference<Headers> lastDownstreamHeaders = new AtomicReference<>();
    private static final HttpServer downstream = startDownstream();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProperties jwtProperties;

    @DynamicPropertySource
    static void routeToDownstream(DynamicPropertyRegistry registry) {
        String url = "http://localhost:" + downstream.getAddress().getPort();
        registry.add("IDENTITY_SERVICE_URL", () -> url);
        registry.add("COURSE_SERVICE_URL", () -> url);
        registry.add("PAYMENT_SERVICE_URL", () -> url);
    }

    @AfterAll
    static void stopDownstream() {
        downstream.stop(0);
    }

    @BeforeEach
    void resetDownstream() {
        lastDownstreamPath.set(null);
        lastDownstreamHeaders.set(null);
    }

    @Test
    void protectedRequestWithoutToken_is401ProblemAndNotForwarded() throws Exception {
        mockMvc.perform(get("/api/v1/courses"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(header().exists("X-Correlation-Id"));

        assertThat(lastDownstreamHeaders.get()).isNull();
    }

    @Test
    void protectedRequestWithForeignToken_is401AndNotForwarded() throws Exception {
        SecretKey foreignKey = new SecretKeySpec(
                "another-secret-that-gateway-does-not-know-0123".getBytes(StandardCharsets.UTF_8), "HmacSHA256");

        mockMvc.perform(get("/api/v1/courses").header(HttpHeaders.AUTHORIZATION, bearer(foreignKey, jwtProperties.issuer())))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(lastDownstreamHeaders.get()).isNull();
    }

    @Test
    void protectedRequestWithValidToken_isForwardedWithAuthorizationAndCorrelationId() throws Exception {
        String authorization = bearer(jwtProperties.secretKey(), jwtProperties.issuer());

        mockMvc.perform(get("/api/v1/courses").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"));

        Headers forwarded = lastDownstreamHeaders.get();
        assertThat(forwarded).isNotNull();
        assertThat(forwarded.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo(authorization);
        assertThat(forwarded.getFirst("X-Correlation-Id")).isNotBlank();
    }

    @Test
    void incomingCorrelationId_isReturnedAndForwarded() throws Exception {
        mockMvc.perform(get("/api/v1/courses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(jwtProperties.secretKey(), jwtProperties.issuer()))
                        .header("X-Correlation-Id", "demo-123"))
                .andExpect(status().isOk())
                .andExpect(header().stringValues("X-Correlation-Id", "demo-123"));

        assertThat(lastDownstreamHeaders.get().getFirst("X-Correlation-Id")).isEqualTo("demo-123");
    }

    @Test
    void loginWithoutToken_isForwarded() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@onlinecourses.kz\",\"password\":\"x\"}"))
                .andExpect(status().isOk());

        assertThat(lastDownstreamHeaders.get()).isNotNull();
    }

    @Test
    void certificateVerificationWithoutToken_isForwarded() throws Exception {
        mockMvc.perform(get("/api/v1/certificates/verify/OC-2026-000003"))
                .andExpect(status().isOk());

        assertThat(lastDownstreamPath.get()).isEqualTo("/api/v1/certificates/verify/OC-2026-000003");
    }

    @Test
    void otherCertificateEndpointsWithoutToken_are401() throws Exception {
        mockMvc.perform(get("/api/v1/certificates/my"))
                .andExpect(status().isUnauthorized());

        assertThat(lastDownstreamHeaders.get()).isNull();
    }

    @Test
    void unknownPathWithToken_is404ProblemFromCommonErrorFormat() throws Exception {
        mockMvc.perform(get("/api/v1/unknown").header(HttpHeaders.AUTHORIZATION, bearer(jwtProperties.secretKey(), jwtProperties.issuer())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.instance").value("/api/v1/unknown"))
                .andExpect(jsonPath("$.timestamp").exists());

        assertThat(lastDownstreamHeaders.get()).isNull();
    }

    @Test
    void healthWithoutToken_isOpen() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void serviceApiDocsWithoutToken_areRewrittenAndKeepGatewayHost() throws Exception {
        mockMvc.perform(get("/course/v3/api-docs").header(HttpHeaders.HOST, "gateway.example:8080"))
                .andExpect(status().isOk());

        assertThat(lastDownstreamPath.get()).isEqualTo("/v3/api-docs");
        assertThat(lastDownstreamHeaders.get().getFirst(HttpHeaders.HOST)).isEqualTo("gateway.example:8080");
    }

    @Test
    void swaggerUiWithoutToken_isOpenAndListsAllServices() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.urls[*].url").value(containsInAnyOrder(
                        "/identity/v3/api-docs", "/course/v3/api-docs", "/enrollment/v3/api-docs", "/payment/v3/api-docs")));
    }

    @Test
    void corsPreflightFromAllowedOrigin_isAcceptedWithoutToken() throws Exception {
        mockMvc.perform(options("/api/v1/courses")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type, X-Correlation-Id"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));

        assertThat(lastDownstreamHeaders.get()).isNull();
    }

    @Test
    void corsPreflightFromOtherOrigin_isRejected() throws Exception {
        mockMvc.perform(options("/api/v1/courses")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    private static String bearer(SecretKey key, String issuer) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("7")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("roles", List.of("STUDENT"))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static HttpServer startDownstream() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                lastDownstreamPath.set(exchange.getRequestURI().getPath());
                lastDownstreamHeaders.set(exchange.getRequestHeaders());
                exchange.getRequestBody().readAllBytes();
                byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                String correlationId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
                if (correlationId != null) {
                    exchange.getResponseHeaders().add("X-Correlation-Id", correlationId);
                }
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
