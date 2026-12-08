package kz.onlinecourses.course;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Course catalog: courses, lessons and seats.
 * Owner: Zhanibek (Platform lead).
 */
@SpringBootApplication(scanBasePackages = {"kz.onlinecourses.course", "kz.onlinecourses.common"})
@ConfigurationPropertiesScan
public class CourseServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CourseServiceApplication.class, args);
    }
}
