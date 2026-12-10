package kz.onlinecourses.course.application;

import kz.onlinecourses.course.domain.Money;

/**
 * Input of "create course" and "update course". Lives in the application layer, so the
 * service does not depend on web DTOs: the controller converts its request into this.
 */
public record CourseCommand(
        String title,
        String description,
        String category,
        Money price,
        int capacity) {
}
