package kz.onlinecourses.enrollment.web.dto;

import jakarta.validation.constraints.Size;
import kz.onlinecourses.enrollment.domain.Enrollment;

public record CancelRequest(@Size(max = Enrollment.MAX_REASON_LENGTH) String reason) {
}
