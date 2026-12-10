package kz.onlinecourses.enrollment.client;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Where course-service is and how long we wait for it. Bound from {@code enrollment.course-service.*}
 * in application.yml; found by {@code @ConfigurationPropertiesScan} on the application class.
 *
 * <p>{@code @Validated}: a missing value stops the service at startup with a clear message,
 * instead of failing later on the first request.
 *
 * @param baseUrl        e.g. http://course-service:8082 (from COURSE_SERVICE_URL)
 * @param connectTimeout how long to wait for the TCP connection
 * @param readTimeout    how long to wait for the response after connecting
 */
@Validated
@ConfigurationProperties("enrollment.course-service")
public record CourseServiceProperties(
        @NotBlank String baseUrl,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout) {
}
