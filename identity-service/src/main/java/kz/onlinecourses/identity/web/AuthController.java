package kz.onlinecourses.identity.web;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import java.net.URI;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.identity.application.AuthService;
import kz.onlinecourses.identity.application.IssuedToken;
import kz.onlinecourses.identity.application.UserService;
import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.mapper.UserMapper;
import kz.onlinecourses.identity.web.dto.LoginRequest;
import kz.onlinecourses.identity.web.dto.RegisterRequest;
import kz.onlinecourses.identity.web.dto.TokenResponse;
import kz.onlinecourses.identity.web.dto.UserResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final UserMapper userMapper;
    private final CurrentUser currentUser;

    public AuthController(AuthService authService, UserService userService, UserMapper userMapper,
                          CurrentUser currentUser) {
        this.authService = authService;
        this.userService = userService;
        this.userMapper = userMapper;
        this.currentUser = currentUser;
    }

    @PostMapping("/register")
    @SecurityRequirements
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        User user = authService.register(request.email(), request.password(), request.fullName());
        URI location = UriComponentsBuilder.fromPath("/api/v1/users/{id}").buildAndExpand(user.getId()).toUri();
        return ResponseEntity.created(location).body(userMapper.toResponse(user));
    }

    @PostMapping("/login")
    @SecurityRequirements
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        IssuedToken token = authService.login(request.email(), request.password());
        return TokenResponse.bearer(token.accessToken(), token.expiresInSeconds());
    }

    @GetMapping("/me")
    public UserResponse me() {
        return userMapper.toResponse(userService.getById(currentUser.id()));
    }
}
