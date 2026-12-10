package kz.onlinecourses.course.application;

import static kz.onlinecourses.course.persistence.CourseSpecifications.hasCategory;
import static kz.onlinecourses.course.persistence.CourseSpecifications.hasStatus;
import static kz.onlinecourses.course.persistence.CourseSpecifications.priceAtMost;

import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.CourseStatus;
import kz.onlinecourses.course.domain.Lesson;
import kz.onlinecourses.course.persistence.CourseRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use cases of the course catalog. Each public method is one transaction.
 *
 * <p>The service only loads, checks who is calling and saves; the business rules
 * themselves (publish, seats, lessons) are inside {@link Course}.
 *
 * <p>{@code userId} is the caller: for now it comes from the X-User-Id header,
 * in task #10 it will come from the JWT.
 */
@Service
public class CourseService {

    private final CourseRepository courses;

    public CourseService(CourseRepository courses) {
        this.courses = courses;
    }

    @Transactional
    public Course create(CourseCommand command, Long teacherId) {
        Course course = Course.draft(command.title(), command.description(), command.category(),
                teacherId, command.price(), command.capacity());
        return courses.save(course);
    }

    @Transactional(readOnly = true)
    public Course get(Long courseId) {
        return loadWithLessons(courseId);
    }

    @Transactional
    public Course update(Long courseId, CourseCommand command, Long userId) {
        Course course = loadWithLessons(courseId);
        requireAuthor(course, userId);
        course.update(command.title(), command.description(), command.category(),
                command.price(), command.capacity());
        return course; // managed entity: Hibernate writes the changes at commit, no save() needed
    }

    @Transactional
    public Course publish(Long courseId, Long userId) {
        Course course = loadWithLessons(courseId);
        requireAuthor(course, userId);
        course.publish();
        return course;
    }

    @Transactional
    public Lesson addLesson(Long courseId, String title, int durationMinutes, Long userId) {
        Course course = loadWithLessons(courseId);
        requireAuthor(course, userId);
        Lesson lesson = course.addLesson(title, durationMinutes);
        // The database assigns the lesson id on INSERT. Flush now, so the controller
        // can put the id into the Location header.
        courses.flush();
        return lesson;
    }

    @Transactional
    public void removeLesson(Long courseId, Long lessonId, Long userId) {
        Course course = loadWithLessons(courseId);
        requireAuthor(course, userId);
        course.removeLesson(lessonId); // orphanRemoval deletes the row at commit
    }

    /**
     * Catalog search. Two queries for any page size: one SELECT for the page and one COUNT.
     * Lessons are not loaded (the list does not show them), so there is no N+1.
     */
    @Transactional(readOnly = true)
    public Page<Course> search(CourseSearchCriteria criteria, Pageable pageable) {
        CourseStatus status = criteria.status() != null ? criteria.status() : CourseStatus.PUBLISHED;
        Specification<Course> filter = Specification.allOf(
                hasCategory(criteria.category()),
                priceAtMost(criteria.maxPrice()),
                hasStatus(status));
        return courses.findAll(filter, pageable);
    }

    // ---- helpers --------------------------------------------------------------------

    private Course loadWithLessons(Long courseId) {
        return courses.findWithLessonsById(courseId)
                .orElseThrow(() -> NotFoundException.of("Course", courseId));
    }

    private static void requireAuthor(Course course, Long userId) {
        if (!course.isOwnedBy(userId)) {
            throw new ForbiddenOperationException("Only the author of the course can change it");
        }
    }
}
