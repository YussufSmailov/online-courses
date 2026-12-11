package kz.onlinecourses.enrollment.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import kz.onlinecourses.enrollment.domain.Enrollment;

public record CancelRequest(
        @Size(max = Enrollment.MAX_REASON_LENGTH) @Schema(example = "Chose a later start date") String reason) {
}
