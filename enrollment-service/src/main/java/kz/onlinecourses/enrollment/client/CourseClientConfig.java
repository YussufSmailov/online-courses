package kz.onlinecourses.enrollment.client;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Builds the RestClient used to call course-service.
 *
 * <p>Starts from Spring Boot's {@link RestClient.Builder}: it already has the JSON converters
 * and metrics/tracing. Every injection point gets a fresh builder, so changing it here does not
 * affect other clients.
 *
 * <p>Timeouts are explicit: without them a hanging course-service would block our request
 * thread for a very long time. The circuit breaker on top of this call comes in task #9.
 */
@Configuration(proxyBeanMethods = false)
class CourseClientConfig {

    static final String COURSE_SERVICE_REST_CLIENT = "courseServiceRestClient";

    @Bean(COURSE_SERVICE_REST_CLIENT)
    RestClient courseServiceRestClient(RestClient.Builder builder, CourseServiceProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        return builder
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
