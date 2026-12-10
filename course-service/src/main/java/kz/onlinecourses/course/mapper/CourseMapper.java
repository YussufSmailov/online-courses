package kz.onlinecourses.course.mapper;

import kz.onlinecourses.course.application.CourseCommand;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.Lesson;
import kz.onlinecourses.course.domain.Money;
import kz.onlinecourses.course.web.dto.CourseRequest;
import kz.onlinecourses.course.web.dto.CourseResponse;
import kz.onlinecourses.course.web.dto.CourseSummaryResponse;
import kz.onlinecourses.course.web.dto.LessonResponse;
import kz.onlinecourses.course.web.dto.MoneyDto;
import kz.onlinecourses.course.web.dto.PageResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.springframework.data.domain.Page;

/**
 * Converts between web DTOs and the domain. MapStruct writes the implementation at compile
 * time (target/generated-sources), so there is no reflection at runtime.
 *
 * <p>unmappedTargetPolicy = ERROR: if a new DTO field has no source, the build fails
 * instead of silently sending null.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface CourseMapper {

    CourseCommand toCommand(CourseRequest request);

    /** lessons -> List<LessonResponse> is generated with {@link #toLessonResponse}. */
    @Mapping(target = "availableSeats", expression = "java(course.availableSeats())")
    CourseResponse toResponse(Course course);

    @Mapping(target = "availableSeats", expression = "java(course.availableSeats())")
    CourseSummaryResponse toSummary(Course course);

    LessonResponse toLessonResponse(Lesson lesson);

    MoneyDto toDto(Money money);

    /** Goes through Money's constructor, so its checks run here too. */
    Money toMoney(MoneyDto dto);

    default PageResponse<CourseSummaryResponse> toPageResponse(Page<Course> page) {
        return new PageResponse<>(
                page.getContent().stream().map(this::toSummary).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
