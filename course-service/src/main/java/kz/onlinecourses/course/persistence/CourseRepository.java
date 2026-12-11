package kz.onlinecourses.course.persistence;

import java.util.Optional;
import kz.onlinecourses.course.domain.Course;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CourseRepository extends JpaRepository<Course, Long>, JpaSpecificationExecutor<Course> {

    @EntityGraph(attributePaths = "lessons")
    Optional<Course> findWithLessonsById(Long id);
}
