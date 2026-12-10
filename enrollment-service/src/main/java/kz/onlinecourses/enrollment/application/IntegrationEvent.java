package kz.onlinecourses.enrollment.application;

public record IntegrationEvent(Long enrollmentId, Object payload) {
}
