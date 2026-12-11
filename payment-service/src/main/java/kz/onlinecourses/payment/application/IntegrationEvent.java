package kz.onlinecourses.payment.application;

public record IntegrationEvent(Long enrollmentId, Object payload) {
}
