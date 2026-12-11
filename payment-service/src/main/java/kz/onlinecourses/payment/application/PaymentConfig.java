package kz.onlinecourses.payment.application;

import kz.onlinecourses.payment.domain.PaymentSimulator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PaymentConfig {

    @Bean
    PaymentSimulator paymentSimulator(PaymentSimulationProperties properties) {
        return new PaymentSimulator(properties.maxAmount(), properties.declinedMethods());
    }
}
