package kz.onlinecourses.payment.web;

import kz.onlinecourses.common.security.PublicEndpoints;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

@Configuration(proxyBeanMethods = false)
class PaymentSecurityConfig {

    @Bean
    PublicEndpoints publicCertificateEndpoints() {
        return PublicEndpoints.of(HttpMethod.GET, CertificateController.VERIFY_PATH);
    }
}
