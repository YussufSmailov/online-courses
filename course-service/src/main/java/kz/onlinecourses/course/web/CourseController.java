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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * REST API of the course catalog. Only HTTP here: validation of input (Bean Validation),
 * DTO <-> domain mapping and status codes. Logic is in CourseService and Course.
 * Errors become ProblemDetail in common (400, 403, 404, 409); nothing is caught here.
 */
@RestController
@RequestMapping(CourseController.BASE_PATH)
public class CourseController {

    static final String BASE_PATH = "/api/v1/courses";

    /** Temporary: who is calling. Replaced by the JWT subject in task #10. */
    static final String USER_ID_HEADER = "X-User-Id";

    private final CourseService courseService;
    private final CourseMapper mapper;

    public CourseController(CourseService courseService, CourseMapper mapper) {
        this.courseService = courseService;
        this.mapper = mapper;
    }

    @PostMapping
    public ResponseEntity<CourseResponse> create(@RequestHeader(USER_ID_HEADER) @Positive Long userId,
                                                 @Valid @RequestBody CourseRequest request) {
        Course course = courseService.create(mapper.toCommand(request), userId);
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
    public CourseResponse update(@PathVariable @Positive Long id,
                                 @RequestHeader(USER_ID_HEADER) @Positive Long userId,
                                 @Valid @RequestBody CourseRequest request) {
        return mapper.toResponse(courseService.update(id, mapper.toCommand(request), userId));
    }

    @PostMapping("/{id}/publish")
    public CourseResponse publish(@PathVariable @Positive Long id,
                                  @RequestHeader(USER_ID_HEADER) @Positive Long userId) {
        return mapper.toResponse(courseService.publish(id, userId));
    }

    @PostMapping("/{id}/lessons")
    public ResponseEntity<LessonResponse> addLesson(@PathVariable @Positive Long id,
                                                    @RequestHeader(USER_ID_HEADER) @Positive Long userId,
                                                    @Valid @RequestBody LessonRequest request) {
        Lesson lesson = courseService.addLesson(id, request.title(), request.durationMinutes(), userId);
        URI location = UriComponentsBuilder.fromPath(BASE_PATH + "/{id}/lessons/{lessonId}")
                .buildAndExpand(id, lesson.getId())
                .toUri();
        return ResponseEntity.created(location).body(mapper.toLessonResponse(lesson));
    }

    @DeleteMapping("/{id}/lessons/{lessonId}")
    public ResponseEntity<Void> removeLesson(@PathVariable @Positive Long id,
                                             @PathVariable @Positive Long lessonId,
                                             @RequestHeader(USER_ID_HEADER) @Positive Long userId) {
        courseService.removeLesson(id, lessonId, userId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Catalog search, e.g. GET /api/v1/courses?category=programming&maxPrice=30000&page=0&size=20.
     * Without status only PUBLISHED courses are returned. Sorted by id, so pages are stable.
     */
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
