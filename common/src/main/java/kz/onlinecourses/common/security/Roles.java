package kz.onlinecourses.common.security;

public final class Roles {

    public static final String STUDENT = "STUDENT";
    public static final String TEACHER = "TEACHER";
    public static final String ADMIN = "ADMIN";

    public static final String AUTHORITY_PREFIX = "ROLE_";

    private Roles() {
    }

    public static String authority(String role) {
        return AUTHORITY_PREFIX + role;
    }
}
