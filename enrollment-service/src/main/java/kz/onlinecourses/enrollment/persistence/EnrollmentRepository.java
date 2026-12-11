package kz.onlinecourses.enrollment.persistence;

import java.util.Collection;
import java.util.Optional;
import kz.onlinecourses.enrollment.domain.Enrollment;
import kz.onlinecourses.enrollment.domain.EnrollmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long>, JpaSpecificationExecutor<Enrollment> {

    boolean existsByStudentIdAndCourseIdAndStatusIn(Long studentId, Long courseId,
                                                    Collection<EnrollmentStatus> statuses);

    Page<Enrollment> findByStudentId(Long studentId, Pageable pageable);

    @EntityGraph(attributePaths = "history")
    Optional<Enrollment> findWithHistoryById(Long id);
}
