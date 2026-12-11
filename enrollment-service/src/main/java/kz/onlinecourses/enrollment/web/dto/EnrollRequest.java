package kz.onlinecourses.enrollment.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import kz.onlinecourses.enrollment.domain.Enrollment;

public record EnrollRequest(
        @NotNull @Positive @Schema(example = "3") Long courseId,
        @Size(max = Enrollment.MAX_PAYMENT_METHOD_LENGTH) @Schema(example = "CARD") String paymentMethod) {
}
