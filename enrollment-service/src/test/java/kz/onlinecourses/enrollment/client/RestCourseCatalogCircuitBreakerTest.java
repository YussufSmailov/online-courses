package kz.onlinecourses.enrollment.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import kz.onlinecourses.enrollment.application.CourseCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.ResourceAccessException;

@SpringBootTest(classes = RestCourseCatalogCircuitBreakerTest.ClientOnly.class, properties = {
        "enrollment.course-service.base-url=http://localhost:1",
        "enrollment.course-service.connect-timeout=500ms",
        "enrollment.course-service.read-timeout=500ms",
        "resilience4j.circuitbreaker.instances.courseService.sliding-window-size=4",
        "resilience4j.circuitbreaker.instances.courseService.minimum-number-of-calls=4",
        "resilience4j.circuitbreaker.instances.courseService.wait-duration-in-open-state=1m",
        "resilience4j.circuitbreaker.instances.courseService.automatic-transition-from-open-to-half-open-enabled=false"
})
class RestCourseCatalogCircuitBreakerTest {

    @Configuration(proxyBeanMethods = false)
    @Import({RestCourseCatalog.class, CourseClientConfig.class})
    @EnableConfigurationProperties(CourseServiceProperties.class)
    @ImportAutoConfiguration({
            AopAutoConfiguration.class,
            CircuitBreakerAutoConfiguration.class,
            RestClientAutoConfiguration.class,
            HttpMessageConvertersAutoConfiguration.class,
            JacksonAutoConfiguration.class})
    static class ClientOnly {
    }

    @Autowired
    private CourseCatalog catalog;

    @Autowired
    private CircuitBreakerRegistry circuitBreakers;

    @Test
    void courseServiceDown_fallbackGives503_thenCircuitOpensAndStopsCalling() {
        CircuitBreaker circuitBreaker = circuitBreakers.circuitBreaker(RestCourseCatalog.CIRCUIT_BREAKER);

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> catalog.getCourse(1L))
                    .isInstanceOf(CourseCatalogUnavailableException.class)
                    .hasCauseInstanceOf(ResourceAccessException.class)
                    .satisfies(e -> assertThat(((CourseCatalogUnavailableException) e).getBody().getDetail())
                            .isEqualTo("Course catalog unavailable"));
        }

        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        assertThatThrownBy(() -> catalog.getCourse(1L))
                .isInstanceOf(CourseCatalogUnavailableException.class)
                .hasCauseInstanceOf(CallNotPermittedException.class);
    }
}
