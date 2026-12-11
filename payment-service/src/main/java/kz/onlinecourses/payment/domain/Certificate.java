package kz.onlinecourses.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "certificates")
public class Certificate {

    static final String NUMBER_PREFIX = "OC-";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30, updatable = false)
    private String number;

    @Column(name = "enrollment_id", nullable = false, updatable = false)
    private Long enrollmentId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private Long studentId;

    @Column(name = "course_id", nullable = false, updatable = false)
    private Long courseId;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    protected Certificate() {

    }

    public static Certificate issue(Long enrollmentId, Long studentId, Long courseId, Instant issuedAt) {
        Certificate certificate = new Certificate();
        certificate.enrollmentId = Objects.requireNonNull(enrollmentId, "enrollmentId");
        certificate.studentId = Objects.requireNonNull(studentId, "studentId");
        certificate.courseId = Objects.requireNonNull(courseId, "courseId");
        certificate.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt");
        certificate.number = numberFor(enrollmentId, issuedAt);
        return certificate;
    }

    static String numberFor(Long enrollmentId, Instant issuedAt) {
        int year = issuedAt.atZone(ZoneOffset.UTC).getYear();
        return NUMBER_PREFIX + year + "-" + String.format(Locale.ROOT, "%06d", enrollmentId);
    }

    public boolean isOwnedBy(Long userId) {
        return studentId.equals(userId);
    }

    public Long getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public Long getEnrollmentId() {
        return enrollmentId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public Long getCourseId() {
        return courseId;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }
}
