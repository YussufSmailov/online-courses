package kz.onlinecourses.identity.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import kz.onlinecourses.common.error.BusinessRuleException;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<UserRole> roles = new HashSet<>();

    protected User() {
    }

    public static User register(String email, String passwordHash, String fullName, Role role, Instant now) {
        User user = new User();
        user.email = normalizeEmail(email);
        user.passwordHash = requireText(passwordHash, "passwordHash");
        user.fullName = requireText(fullName, "fullName").trim();
        user.enabled = true;
        user.createdAt = Objects.requireNonNull(now, "now");
        user.grant(role);
        return user;
    }

    public static String normalizeEmail(String email) {
        return requireText(email, "email").trim().toLowerCase(Locale.ROOT);
    }

    public void grant(Role role) {
        Objects.requireNonNull(role, "role");
        if (!hasRole(role)) {
            roles.add(new UserRole(this, role));
        }
    }

    public void changeRoles(Set<Role> newRoles, long activeAdminCount) {
        if (newRoles == null || newRoles.isEmpty()) {
            throw new BusinessRuleException("A user must have at least one role");
        }
        if (!newRoles.contains(Role.ADMIN)) {
            requireNotLastActiveAdmin(activeAdminCount, "The last active administrator cannot lose the ADMIN role");
        }
        roles.removeIf(userRole -> !newRoles.contains(userRole.getRole()));
        newRoles.forEach(this::grant);
    }

    public void block(long activeAdminCount) {
        if (!enabled) {
            return;
        }
        requireNotLastActiveAdmin(activeAdminCount, "The last active administrator cannot be blocked");
        enabled = false;
    }

    public boolean isActiveAdmin() {
        return enabled && hasRole(Role.ADMIN);
    }

    public boolean hasRole(Role role) {
        return roles.stream().anyMatch(userRole -> userRole.getRole() == role);
    }

    public List<String> getRoleNames() {
        return roles.stream().map(userRole -> userRole.getRole().name()).sorted().toList();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Set<UserRole> getRoles() {
        return Set.copyOf(roles);
    }

    private void requireNotLastActiveAdmin(long activeAdminCount, String message) {
        if (isActiveAdmin() && activeAdminCount <= 1) {
            throw new BusinessRuleException(message);
        }
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }
}
