package kz.onlinecourses.identity.application;

import java.time.Clock;
import java.util.UUID;
import kz.onlinecourses.common.error.ConflictException;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.persistence.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;
    private final String dummyPasswordHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public User register(String email, String rawPassword, String fullName) {
        String normalizedEmail = User.normalizeEmail(email);
        if (users.existsByEmail(normalizedEmail)) {
            throw new ConflictException("Email " + normalizedEmail + " is already registered");
        }
        User user = User.register(normalizedEmail, passwordEncoder.encode(rawPassword), fullName,
                Role.STUDENT, clock.instant());
        return users.save(user);
    }

    @Transactional(readOnly = true)
    public IssuedToken login(String email, String rawPassword) {
        User user = users.findByEmail(User.normalizeEmail(email)).orElse(null);
        String hashToCheck = user != null ? user.getPasswordHash() : dummyPasswordHash;
        boolean passwordMatches = passwordEncoder.matches(rawPassword, hashToCheck);
        if (user == null || !passwordMatches || !user.isEnabled()) {
            throw new BadCredentialsException("Invalid email or password");
        }
        return jwtService.issue(user);
    }
}
