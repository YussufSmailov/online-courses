package kz.onlinecourses.course;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Course catalog: courses, lessons and seats.
 * Owner: Zhanibek (Platform lead).
 *
 * <p>Scans only this service's package. Beans from common are registered by its
 * auto-configurations (META-INF/spring/...AutoConfiguration.imports) with their conditions;
 * scanning common directly would bypass those conditions (e.g. the security error handler
 * would load without Spring Security on the classpath and the app would fail to start).
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CourseServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CourseServiceApplication.class, args);
    }
}
