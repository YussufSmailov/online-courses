package kz.onlinecourses.enrollment.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.net.URI;
import java.util.List;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.enrollment.application.EnrollmentSearchCriteria;
import kz.onlinecourses.enrollment.application.EnrollmentService;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import kz.onlinecourses.enrollment.mapper.EnrollmentMapper;
import kz.onlinecourses.enrollment.web.dto.CancelRequest;
import kz.onlinecourses.enrollment.web.dto.EnrollRequest;
import kz.onlinecourses.enrollment.web.dto.EnrollmentResponse;
import kz.onlinecourses.enrollment.web.dto.PageResponse;
import kz.onlinecourses.enrollment.web.dto.StatusHistoryResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * REST API of enrollments. Only HTTP here: input validation (Bean Validation), DTO mapping and
 * status codes. Logic is in EnrollmentService and Enrollment. Errors become ProblemDetail in
 */
@RestController
@RequestMapping(EnrollmentController.BASE_PATH)
public class EnrollmentController {

    static final String BASE_PATH = "/api/v1/enrollments";

    /** Newest first; id is unique, so the order is stable between pages. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private final EnrollmentService enrollmentService;
    private final EnrollmentMapper mapper;
    private final CurrentUser currentUser;

    public EnrollmentController(EnrollmentService enrollmentService, EnrollmentMapper mapper, CurrentUser currentUser) {
        this.enrollmentService = enrollmentService;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    /** 201 + Location: /api/v1/enrollments/{id}. 404 unknown course, 409 duplicate or course not published. */
    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<EnrollmentResponse> enroll(@Valid @RequestBody EnrollRequest request) {
        Enrollment enrollment = enrollmentService.enroll(currentUser.id(), request.courseId(), request.paymentMethod());
        URI location = UriComponentsBuilder.fromPath(BASE_PATH + "/{id}")
                .buildAndExpand(enrollment.getId())
                .toUri();
        return ResponseEntity.created(location).body(mapper.toResponse(enrollment));
    }

    @GetMapping("/{id}")
    public EnrollmentResponse get(@PathVariable @Positive Long id) {
        return mapper.toResponse(enrollmentService.get(id));
    }

    /** Enrollments of the caller. A literal path: Spring prefers it over /{id}. */
    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<EnrollmentResponse> my(@RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return mapper.toPageResponse(enrollmentService.findMy(currentUser.id(), PageRequest.of(page, size, NEWEST_FIRST)));
    }

    /** Search, e.g. GET /api/v1/enrollments?status=ACTIVE&courseId=1&page=0&size=20. Every filter is optional. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<EnrollmentResponse> search(@RequestParam(required = false) EnrollmentStatus status,
                                                   @RequestParam(required = false) @Positive Long courseId,
                                                   @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        EnrollmentSearchCriteria criteria = new EnrollmentSearchCriteria(status, courseId);
        return mapper.toPageResponse(enrollmentService.search(criteria, PageRequest.of(page, size, NEWEST_FIRST)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('STUDENT', 'ADMIN')")
    public ResponseEntity<Void> cancel(@PathVariable @Positive Long id,
                                       @Valid @RequestBody(required = false) CancelRequest request) {
        enrollmentService.cancel(id, request != null ? request.reason() : null);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('STUDENT', 'ADMIN')")
    public EnrollmentResponse complete(@PathVariable @Positive Long id) {
        return mapper.toResponse(enrollmentService.complete(id));
    }

    @GetMapping("/{id}/history")
    public List<StatusHistoryResponse> history(@PathVariable @Positive Long id) {
        return mapper.toHistoryResponses(enrollmentService.history(id));
    }
}
