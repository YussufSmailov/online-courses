package kz.onlinecourses.enrollment.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import kz.onlinecourses.enrollment.domain.Enrollment;

/**
 */
public record EnrollRequest(
        @NotNull @Positive Long courseId,
        @Size(max = Enrollment.MAX_PAYMENT_METHOD_LENGTH) String paymentMethod) {
}
