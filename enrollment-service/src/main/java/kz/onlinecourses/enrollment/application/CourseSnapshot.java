package kz.onlinecourses.enrollment.application;

import kz.onlinecourses.enrollment.domain.Money;

public record CourseSnapshot(Long id, String title, String status, Money price) {

    static final String PUBLISHED = "PUBLISHED";

    public boolean isPublished() {
        return PUBLISHED.equals(status);
    }
}
