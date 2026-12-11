package kz.onlinecourses.course.application;

import kz.onlinecourses.course.domain.Money;

public record CourseCommand(
        String title,
        String description,
        String category,
        Money price,
        int capacity) {
}
