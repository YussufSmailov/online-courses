package kz.onlinecourses.identity.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.common.error.ErrorHandlingAutoConfiguration;
import kz.onlinecourses.common.security.JwtSecurityAutoConfiguration;
import kz.onlinecourses.identity.application.AuthService;
import kz.onlinecourses.identity.application.IssuedToken;
import kz.onlinecourses.identity.application.UserService;
import kz.onlinecourses.identity.config.SecurityConfig;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.mapper.UserMapperImpl;
import kz.onlinecourses.identity.support.TestJwt;
import kz.onlinecourses.identity.support.TestUsers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {AuthController.class, UserController.class}, properties = TestJwt.SECRET_PROPERTY)
@Import({SecurityConfig.class, UserMapperImpl.class})
@ImportAutoConfiguration({JwtSecurityAutoConfiguration.class, ErrorHandlingAutoConfiguration.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserService userService;

    @Test
    void registerReturns201WithLocationAndNoPassword() throws Exception {
        when(authService.register("new@example.com", "Secret123!", "New User"))
                .thenReturn(TestUsers.stored(7L, "new@example.com", Role.STUDENT));

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "new@example.com", "password": "Secret123!", "fullName": "New User"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/users/7"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.email").value("new@example.com"))
                .andExpect(jsonPath("$.roles[0]").value("STUDENT"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registerWithInvalidBodyIs400() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "not-an-email", "password": "short", "fullName": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(authService);
    }

    @Test
    void registerWithTakenEmailIs409() throws Exception {
        when(authService.register("taken@example.com", "Secret123!", "Taken"))
                .thenThrow(new ConflictException("Email taken@example.com is already registered"));

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "taken@example.com", "password": "Secret123!", "fullName": "Taken"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Email taken@example.com is already registered"));
    }

    @Test
    void loginReturns200WithBearerToken() throws Exception {
        when(authService.login("student@onlinecourses.kz", "Student123!"))
                .thenReturn(new IssuedToken("signed.jwt.value", 3600));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "student@onlinecourses.kz", "password": "Student123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("signed.jwt.value"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }

    @Test
    void loginWithWrongPasswordIs401() throws Exception {
        when(authService.login("student@onlinecourses.kz", "wrong-password"))
                .thenThrow(new BadCredentialsException("Invalid email or password"));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "student@onlinecourses.kz", "password": "wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.detail").value("Invalid email or password."));
    }

    @Test
    void meWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meWithTokenReturnsCurrentUser() throws Exception {
        when(userService.getById(5L)).thenReturn(TestUsers.stored(5L, "me@example.com", Role.STUDENT));

        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, TestJwt.bearer(5L, "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.email").value("me@example.com"));
    }
}
