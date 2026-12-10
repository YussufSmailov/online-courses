package kz.onlinecourses.common.security;

import kz.onlinecourses.common.error.ForbiddenOperationException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public class CurrentUser {

    public Long id() {
        return Long.valueOf(jwt().getSubject());
    }

    public String email() {
        return jwt().getClaimAsString(JwtClaims.EMAIL);
    }

    public boolean hasRole(String role) {
        String authority = Roles.authority(role);
        return authentication().getAuthorities().stream()
                .anyMatch(granted -> authority.equals(granted.getAuthority()));
    }

    public boolean isAdmin() {
        return hasRole(Roles.ADMIN);
    }

    public boolean isOwner(Long ownerId) {
        return ownerId != null && ownerId.equals(id());
    }

    public boolean isOwnerOrAdmin(Long ownerId) {
        return isAdmin() || isOwner(ownerId);
    }

    public void requireOwnerOrAdmin(Long ownerId, String message) {
        if (!isOwnerOrAdmin(ownerId)) {
            throw new ForbiddenOperationException(message);
        }
    }

    private Jwt jwt() {
        if (authentication() instanceof JwtAuthenticationToken token) {
            return token.getToken();
        }
        throw new AuthenticationCredentialsNotFoundException("No authenticated user");
    }

    private Authentication authentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new AuthenticationCredentialsNotFoundException("No authenticated user");
        }
        return authentication;
    }
}
