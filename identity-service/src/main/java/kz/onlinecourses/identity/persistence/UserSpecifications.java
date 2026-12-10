package kz.onlinecourses.identity.persistence;

import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.Locale;
import kz.onlinecourses.identity.domain.Role;
import kz.onlinecourses.identity.domain.User;
import kz.onlinecourses.identity.domain.UserRole;
import org.springframework.data.jpa.domain.Specification;

public final class UserSpecifications {

    private static final char ESCAPE = '\\';

    private UserSpecifications() {
    }

    public static Specification<User> matching(String emailFragment, Role role) {
        Specification<User> spec = (root, query, cb) -> cb.conjunction();
        if (emailFragment != null && !emailFragment.isBlank()) {
            spec = spec.and(emailContains(emailFragment));
        }
        if (role != null) {
            spec = spec.and(hasRole(role));
        }
        return spec;
    }

    static Specification<User> emailContains(String fragment) {
        String pattern = "%" + escapeLike(fragment.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.<String>get("email")), pattern, ESCAPE);
    }

    static Specification<User> hasRole(Role role) {
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<UserRole> userRole = subquery.from(UserRole.class);
            subquery.select(userRole.<Long>get("id"))
                    .where(cb.equal(userRole.get("user"), root), cb.equal(userRole.get("role"), role));
            return cb.exists(subquery);
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
