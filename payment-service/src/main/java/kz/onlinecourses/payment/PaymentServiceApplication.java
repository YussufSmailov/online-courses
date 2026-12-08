package kz.onlinecourses.payment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Simulated payments and certificates. Optional step of the saga.
 * Owner: Akezhan (Quality lead).
 */
@SpringBootApplication(scanBasePackages = {"kz.onlinecourses.payment", "kz.onlinecourses.common"})
@ConfigurationPropertiesScan
public class PaymentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentServiceApplication.class, args);
    }
}
