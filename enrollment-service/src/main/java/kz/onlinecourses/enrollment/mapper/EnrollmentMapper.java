package kz.onlinecourses.enrollment.mapper;

import java.util.List;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatusHistory;
import kz.onlinecourses.enrollment.domain.Money;
import kz.onlinecourses.enrollment.web.dto.EnrollmentResponse;
import kz.onlinecourses.enrollment.web.dto.MoneyDto;
import kz.onlinecourses.enrollment.web.dto.PageResponse;
import kz.onlinecourses.enrollment.web.dto.StatusHistoryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.springframework.data.domain.Page;

/**
 * Domain -> web DTOs. MapStruct writes the implementation at compile time
 * (target/generated-sources/annotations/.../EnrollmentMapperImpl.java), no reflection at runtime.
 *
 * <p>unmappedTargetPolicy = ERROR: if a DTO gets a field with no source, the build fails
 * instead of silently sending null.
 *
 * <p>Only one direction: requests carry just ids and a reason, which the controller passes on directly.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface EnrollmentMapper {

    /** Does not touch history, so mapping a page never triggers a lazy load (no N+1). */
    EnrollmentResponse toResponse(Enrollment enrollment);

    StatusHistoryResponse toHistoryResponse(EnrollmentStatusHistory entry);

    List<StatusHistoryResponse> toHistoryResponses(List<EnrollmentStatusHistory> history);

    MoneyDto toDto(Money money);

    default PageResponse<EnrollmentResponse> toPageResponse(Page<Enrollment> page) {
        return new PageResponse<>(
                page.getContent().stream().map(this::toResponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
