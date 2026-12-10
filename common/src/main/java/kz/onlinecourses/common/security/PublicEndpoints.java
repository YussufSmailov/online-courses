package kz.onlinecourses.common.security;

import java.util.List;
import org.springframework.http.HttpMethod;

public record PublicEndpoints(HttpMethod method, List<String> patterns) {

    public PublicEndpoints {
        if (patterns == null || patterns.isEmpty()) {
            throw new IllegalArgumentException("At least one path pattern is required");
        }
        patterns = List.copyOf(patterns);
    }

    public static PublicEndpoints of(HttpMethod method, String... patterns) {
        return new PublicEndpoints(method, List.of(patterns));
    }

    public static PublicEndpoints anyMethod(String... patterns) {
        return new PublicEndpoints(null, List.of(patterns));
    }

    String[] patternArray() {
        return patterns.toArray(String[]::new);
    }
}
