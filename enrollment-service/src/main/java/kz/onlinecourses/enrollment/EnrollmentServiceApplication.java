package kz.onlinecourses.enrollment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Enrollments, the core aggregate, and the enrollment saga.
 * Owner: Yusuf (Integration lead).
 */
@SpringBootApplication(scanBasePackages = {"kz.onlinecourses.enrollment", "kz.onlinecourses.common"})
@ConfigurationPropertiesScan
public class EnrollmentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EnrollmentServiceApplication.class, args);
    }
}
