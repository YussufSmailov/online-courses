package kz.onlinecourses.enrollment.client;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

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
                .requestInterceptor(new ForwardCallerHeadersInterceptor())
                .build();
    }
}
