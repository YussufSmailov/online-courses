package kz.onlinecourses.enrollment.application;

/**
 * What enrollment needs to know about a course, without knowing how it is fetched.
 *
 * <p>A port: the application layer declares it, the {@code client} package implements it over
 * HTTP (RestCourseCatalog). In unit tests it is a Mockito mock, so EnrollmentService is tested
 * without a running course-service.
 */
public interface CourseCatalog {

    /**
     * @throws kz.onlinecourses.common.error.NotFoundException if the course does not exist
     */
    CourseSnapshot getCourse(Long courseId);
}
