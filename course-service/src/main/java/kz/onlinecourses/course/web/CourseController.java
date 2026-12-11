package kz.onlinecourses.course.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import kz.onlinecourses.course.application.CourseSearchCriteria;
import kz.onlinecourses.course.application.CourseService;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.CourseStatus;
import kz.onlinecourses.course.domain.Lesson;
import kz.onlinecourses.course.mapper.CourseMapper;
import kz.onlinecourses.course.web.dto.CourseRequest;
import kz.onlinecourses.course.web.dto.CourseResponse;
import kz.onlinecourses.course.web.dto.CourseSummaryResponse;
import kz.onlinecourses.course.web.dto.LessonRequest;
import kz.onlinecourses.course.web.dto.LessonResponse;
import kz.onlinecourses.course.web.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping(CourseController.BASE_PATH)
public class CourseController {

    static final String BASE_PATH = "/api/v1/courses";

    private final CourseService courseService;
    private final CourseMapper mapper;

    public CourseController(CourseService courseService, CourseMapper mapper) {
        this.courseService = courseService;
        this.mapper = mapper;
    }

    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<CourseResponse> create(@Valid @RequestBody CourseRequest request) {
        Course course = courseService.create(mapper.toCommand(request));
        URI location = UriComponentsBuilder.fromPath(BASE_PATH + "/{id}")
                .buildAndExpand(course.getId())
                .toUri();
        return ResponseEntity.created(location).body(mapper.toResponse(course));
    }

    @GetMapping("/{id}")
    public CourseResponse get(@PathVariable @Positive Long id) {
        return mapper.toResponse(courseService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public CourseResponse update(@PathVariable @Positive Long id,
                                 @Valid @RequestBody CourseRequest request) {
        return mapper.toResponse(courseService.update(id, mapper.toCommand(request)));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public CourseResponse publish(@PathVariable @Positive Long id) {
        return mapper.toResponse(courseService.publish(id));
    }

    @PostMapping("/{id}/lessons")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<LessonResponse> addLesson(@PathVariable @Positive Long id,
                                                    @Valid @RequestBody LessonRequest request) {
        Lesson lesson = courseService.addLesson(id, request.title(), request.durationMinutes());
        URI location = UriComponentsBuilder.fromPath(BASE_PATH + "/{id}/lessons/{lessonId}")
                .buildAndExpand(id, lesson.getId())
                .toUri();
        return ResponseEntity.created(location).body(mapper.toLessonResponse(lesson));
    }

    @DeleteMapping("/{id}/lessons/{lessonId}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<Void> removeLesson(@PathVariable @Positive Long id,
                                             @PathVariable @Positive Long lessonId) {
        courseService.removeLesson(id, lessonId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public PageResponse<CourseSummaryResponse> search(
            @RequestParam(required = false) @Size(max = 100) String category,
            @RequestParam(required = false) @PositiveOrZero BigDecimal maxPrice,
            @RequestParam(required = false) CourseStatus status,
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        CourseSearchCriteria criteria = new CourseSearchCriteria(category, maxPrice, status);
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("id"));
        return mapper.toPageResponse(courseService.search(criteria, pageRequest));
    }
}
