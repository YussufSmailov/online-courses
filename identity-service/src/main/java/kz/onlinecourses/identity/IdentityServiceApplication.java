package kz.onlinecourses.identity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Users, roles, registration, login and JWT tokens.
 * Owner: Edige (Security lead).
 */
@SpringBootApplication(scanBasePackages = {"kz.onlinecourses.identity", "kz.onlinecourses.common"})
@ConfigurationPropertiesScan
public class IdentityServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdentityServiceApplication.class, args);
    }
}
