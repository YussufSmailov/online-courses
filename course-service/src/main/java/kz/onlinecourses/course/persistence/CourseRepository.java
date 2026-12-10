package kz.onlinecourses.course.persistence;

import java.util.Optional;
import kz.onlinecourses.course.domain.Course;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Courses with their lessons (one aggregate, one repository: lessons have no repository
 * of their own, they are saved and deleted through the course by cascade).
 *
 * <p>JpaSpecificationExecutor adds {@code findAll(Specification, Pageable)} for the catalog
 * search with optional filters (see {@link CourseSpecifications}).
 */
public interface CourseRepository extends JpaRepository<Course, Long>, JpaSpecificationExecutor<Course> {

    /**
     * Loads the course and its lessons in one SELECT (LEFT JOIN), instead of a second
     * query when the lessons are first touched.
     */
    @EntityGraph(attributePaths = "lessons")
    Optional<Course> findWithLessonsById(Long id);
}
