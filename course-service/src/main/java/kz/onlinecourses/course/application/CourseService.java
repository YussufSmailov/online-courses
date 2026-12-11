package kz.onlinecourses.course.application;

import static kz.onlinecourses.course.persistence.CourseSpecifications.anyCourse;
import static kz.onlinecourses.course.persistence.CourseSpecifications.hasCategory;
import static kz.onlinecourses.course.persistence.CourseSpecifications.hasStatus;
import static kz.onlinecourses.course.persistence.CourseSpecifications.priceAtMost;
import static kz.onlinecourses.course.persistence.CourseSpecifications.publishedOrDraftOf;

import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.common.security.Roles;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.CourseStatus;
import kz.onlinecourses.course.domain.Lesson;
import kz.onlinecourses.course.persistence.CourseRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseService {

    static final String AUTHOR_ONLY = "Only the author of the course or an admin can change it";

    private final CourseRepository courses;
    private final CurrentUser currentUser;

    public CourseService(CourseRepository courses, CurrentUser currentUser) {
        this.courses = courses;
        this.currentUser = currentUser;
    }

    @Transactional
    public Course create(CourseCommand command) {
        Course course = Course.draft(command.title(), command.description(), command.category(),
                currentUser.id(), command.price(), command.capacity());
        return courses.save(course);
    }

    @Transactional(readOnly = true)
    public Course get(Long courseId) {
        return loadVisible(courseId);
    }

    @Transactional
    public Course update(Long courseId, CourseCommand command) {
        Course course = loadForChange(courseId);
        course.update(command.title(), command.description(), command.category(),
                command.price(), command.capacity());
        return course;
    }

    @Transactional
    public Course publish(Long courseId) {
        Course course = loadForChange(courseId);
        course.publish();
        return course;
    }

    @Transactional
    public Lesson addLesson(Long courseId, String title, int durationMinutes) {
        Course course = loadForChange(courseId);
        Lesson lesson = course.addLesson(title, durationMinutes);
        courses.flush();
        return lesson;
    }

    @Transactional
    public void removeLesson(Long courseId, Long lessonId) {
        Course course = loadForChange(courseId);
        course.removeLesson(lessonId);
    }

    @Transactional(readOnly = true)
    public Page<Course> search(CourseSearchCriteria criteria, Pageable pageable) {
        CourseStatus status = criteria.status() != null ? criteria.status() : CourseStatus.PUBLISHED;
        Specification<Course> filter = Specification.allOf(
                hasCategory(criteria.category()),
                priceAtMost(criteria.maxPrice()),
                hasStatus(status),
                visibleToCurrentUser());
        return courses.findAll(filter, pageable);
    }

    private Specification<Course> visibleToCurrentUser() {
        if (currentUser.isAdmin()) {
            return anyCourse();
        }
        if (currentUser.hasRole(Roles.TEACHER)) {
            return publishedOrDraftOf(currentUser.id());
        }
        return hasStatus(CourseStatus.PUBLISHED);
    }

    private Course loadForChange(Long courseId) {
        Course course = loadVisible(courseId);
        currentUser.requireOwnerOrAdmin(course.getTeacherId(), AUTHOR_ONLY);
        return course;
    }

    private Course loadVisible(Long courseId) {
        Course course = loadWithLessons(courseId);
        if (!isVisibleToCurrentUser(course)) {
            throw NotFoundException.of("Course", courseId);
        }
        return course;
    }

    private boolean isVisibleToCurrentUser(Course course) {
        if (course.getStatus() != CourseStatus.DRAFT || currentUser.isAdmin()) {
            return true;
        }
        return currentUser.hasRole(Roles.TEACHER) && course.isOwnedBy(currentUser.id());
    }

    private Course loadWithLessons(Long courseId) {
        return courses.findWithLessonsById(courseId)
                .orElseThrow(() -> NotFoundException.of("Course", courseId));
    }
}
