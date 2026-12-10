package kz.onlinecourses.identity.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import kz.onlinecourses.common.error.BusinessRuleException;
import kz.onlinecourses.common.error.ErrorHandlingAutoConfiguration;
import kz.onlinecourses.common.security.JwtSecurityAutoConfiguration;
import kz.onlinecourses.identity.application.AuthService;
import kz.onlinecourses.identity.application.UserSearchCriteria;
import kz.onlinecourses.identity.application.UserService;
import kz.onlinecourses.identity.config.SecurityConfig;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.mapper.UserMapperImpl;
import kz.onlinecourses.identity.support.TestJwt;
import kz.onlinecourses.identity.support.TestUsers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {AuthController.class, UserController.class}, properties = TestJwt.SECRET_PROPERTY)
@Import({SecurityConfig.class, UserMapperImpl.class})
@ImportAutoConfiguration({JwtSecurityAutoConfiguration.class, ErrorHandlingAutoConfiguration.class})
class UserControllerTest {

    private static final long ADMIN_ID = 1L;
    private static final long STUDENT_ID = 5L;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private AuthService authService;

    @Test
    void searchWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/v1/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(userService);
    }

    @Test
    void tokenSignedWithAnotherKeyIs401() throws Exception {
        mvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearerSignedWithOtherKey(ADMIN_ID, "ADMIN")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(userService);
    }

    @Test
    void expiredTokenIs401() throws Exception {
        mvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearerExpired(ADMIN_ID, "ADMIN")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(userService);
    }

    @Test
    void searchAsStudentIs403() throws Exception {
        mvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(STUDENT_ID, "STUDENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(userService);
    }

    @Test
    void searchAsAdminPassesFiltersAndReturnsPage() throws Exception {
        User teacher = TestUsers.stored(2L, "teacher@onlinecourses.kz", Role.TEACHER);
        when(userService.search(eq(new UserSearchCriteria("teacher", Role.TEACHER)), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(teacher), PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/v1/users")
                        .param("email", "teacher")
                        .param("role", "TEACHER")
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(ADMIN_ID, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value("teacher@onlinecourses.kz"))
                .andExpect(jsonPath("$.content[0].roles[0]").value("TEACHER"))
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void searchWithUnknownRoleIs400() throws Exception {
        mvc.perform(get("/api/v1/users")
                        .param("role", "SUPERUSER")
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(ADMIN_ID, "ADMIN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(userService);
    }

    @Test
    void studentCanReadOwnProfile() throws Exception {
        when(userService.getById(STUDENT_ID))
                .thenReturn(TestUsers.stored(STUDENT_ID, "student@onlinecourses.kz", Role.STUDENT));

        mvc.perform(get("/api/v1/users/{id}", STUDENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(STUDENT_ID, "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(STUDENT_ID));
    }

    @Test
    void studentCannotReadSomeoneElsesProfile() throws Exception {
        mvc.perform(get("/api/v1/users/{id}", 99L)
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(STUDENT_ID, "STUDENT")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    void adminChangesRoles() throws Exception {
        User user = TestUsers.stored(9L, "user@example.com", Role.TEACHER);
        when(userService.changeRoles(9L, Set.of(Role.TEACHER))).thenReturn(user);

        mvc.perform(put("/api/v1/users/{id}/roles", 9L)
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles": ["TEACHER"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("TEACHER"));
    }

    @Test
    void changeRolesWithEmptySetIs400() throws Exception {
        mvc.perform(put("/api/v1/users/{id}/roles", 9L)
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles": []}
                                """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(userService);
    }

    @Test
    void teacherCannotChangeRoles() throws Exception {
        mvc.perform(put("/api/v1/users/{id}/roles", 9L)
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(2L, "TEACHER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles": ["ADMIN"]}
                                """))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    void adminBlocksUserWith204() throws Exception {
        mvc.perform(patch("/api/v1/users/{id}/block", 9L)
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(ADMIN_ID, "ADMIN")))
                .andExpect(status().isNoContent());
        verify(userService).block(9L);
    }

    @Test
    void blockingLastAdminIs409() throws Exception {
        doThrow(new BusinessRuleException("The last active administrator cannot be blocked"))
                .when(userService).block(ADMIN_ID);

        mvc.perform(patch("/api/v1/users/{id}/block", ADMIN_ID)
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(ADMIN_ID, "ADMIN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The last active administrator cannot be blocked"));
    }

    @Test
    void studentCannotBlockUsers() throws Exception {
        mvc.perform(patch("/api/v1/users/{id}/block", 9L)
                        .header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(STUDENT_ID, "STUDENT")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }
}
