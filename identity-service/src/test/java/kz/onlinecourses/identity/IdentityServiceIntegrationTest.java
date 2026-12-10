package kz.onlinecourses.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.util.UUID;
import kz.onlinecourses.identity.application.UserSearchCriteria;
import kz.onlinecourses.identity.application.UserService;
import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.persistence.UserRepository;
import kz.onlinecourses.identity.support.TestJwt;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = TestJwt.SECRET_PROPERTY)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class IdentityServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Flyway flyway;

    @Autowired
    private UserRepository users;

    @Autowired
    private UserService userService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void migrationsAreAppliedAndDemoUsersExist() {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");
        User admin = users.findByEmail("admin@onlinecourses.kz").orElseThrow();
        assertThat(admin.getRoleNames()).containsExactly("ADMIN");
        assertThat(admin.isEnabled()).isTrue();
    }

    @Test
    void registerLoginAndMeWorkOnRealDatabase() throws Exception {
        String email = uniqueEmail();

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles[0]").value("STUDENT"))
                .andExpect(jsonPath("$.password").doesNotExist());

        String token = login(email, "Secret123!");

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void registeringTheSameEmailTwiceIs409() throws Exception {
        String email = uniqueEmail();
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(registerJson(email)))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(registerJson(email)))
                .andExpect(status().isConflict());
    }

    @Test
    void blockedUserCannotLogin() throws Exception {
        String email = uniqueEmail();
        String body = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number userId = JsonPath.read(body, "$.id");
        String adminToken = login("admin@onlinecourses.kz", "Admin123!");

        mvc.perform(patch("/api/v1/users/{id}/block", userId.longValue())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, "Secret123!")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void lastAdminCannotBeBlocked() throws Exception {
        String adminToken = login("admin@onlinecourses.kz", "Admin123!");
        Long adminId = users.findByEmail("admin@onlinecourses.kz").orElseThrow().getId();

        mvc.perform(patch("/api/v1/users/{id}/block", adminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict());

        assertThat(users.findByEmail("admin@onlinecourses.kz").orElseThrow().isEnabled()).isTrue();
    }

    @Test
    void searchLoadsRolesWithoutNPlusOne() {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        Page<User> page = userService.search(new UserSearchCriteria(null, null), PageRequest.of(0, 10, Sort.by("id")));

        assertThat(page.getContent()).hasSizeGreaterThanOrEqualTo(3);
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(3);
        assertThat(page.getContent()).allSatisfy(user -> assertThat(user.getRoleNames()).isNotEmpty());
    }

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private static String uniqueEmail() {
        return "it-" + UUID.randomUUID() + "@example.com";
    }

    private static String registerJson(String email) {
        return """
                {"email": "%s", "password": "Secret123!", "fullName": "Integration User"}
                """.formatted(email);
    }

    private static String loginJson(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }
}
