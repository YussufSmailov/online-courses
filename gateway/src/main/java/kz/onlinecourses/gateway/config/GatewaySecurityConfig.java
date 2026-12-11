package kz.onlinecourses.gateway.config;

import kz.onlinecourses.common.security.PublicEndpoints;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

@Configuration(proxyBeanMethods = false)
public class GatewaySecurityConfig {

    @Bean
    PublicEndpoints publicAuthEndpoints() {
        return PublicEndpoints.of(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login");
    }

    @Bean
    PublicEndpoints publicCertificateVerification() {
        return PublicEndpoints.of(HttpMethod.GET, "/api/v1/certificates/verify/*");
    }

    @Bean
    PublicEndpoints publicServiceApiDocs() {
        return PublicEndpoints.of(HttpMethod.GET,
                "/identity/v3/api-docs", "/course/v3/api-docs", "/enrollment/v3/api-docs", "/payment/v3/api-docs");
    }
}
