package kz.onlinecourses.course.domain;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import kz.onlinecourses.common.error.BusinessRuleException;
import kz.onlinecourses.common.error.NotFoundException;

/**
 * Aggregate root of the catalog: a course with its lessons and seats.
 *
 * <p>All business rules live here, not in services: the state can change only through
 * the methods below (no setters), and each method refuses a change that breaks a rule
 * with {@link BusinessRuleException} (409).
 *
 * <p>{@code @Version} protects seats: if two requests reserve the last seat at the same
 * time, the second commit fails with an optimistic lock error (409) instead of overbooking.
 */
@Entity
@Table(name = "courses")
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 5000)
    private String description;

    @Column(nullable = false, length = 100)
    private String category;

    @Column(name = "teacher_id", nullable = false, updatable = false)
    private Long teacherId;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "amount", column = @Column(name = "price_amount", nullable = false, precision = 12, scale = 2)),
            @AttributeOverride(name = "currency", column = @Column(name = "price_currency", nullable = false, length = 3))
    })
    private Money price;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "reserved_seats", nullable = false)
    private int reservedSeats;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CourseStatus status;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<Lesson> lessons = new ArrayList<>();

    protected Course() {
        // for JPA
    }

    /** A new course always starts as a DRAFT with no lessons and no reserved seats. */
    public static Course draft(String title, String description, String category,
                               Long teacherId, Money price, int capacity) {
        Course course = new Course();
        course.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        course.status = CourseStatus.DRAFT;
        course.reservedSeats = 0;
        course.applyDetails(title, description, category, price, capacity);
        return course;
    }

    // ---- editing --------------------------------------------------------------------

    public void update(String title, String description, String category, Money price, int capacity) {
        requireNotArchived("An archived course cannot be changed");
        if (capacity < reservedSeats) {
            throw new BusinessRuleException("Capacity cannot be less than the " + reservedSeats
                    + " seat(s) already reserved");
        }
        applyDetails(title, description, category, price, capacity);
    }

    public void publish() {
        if (status == CourseStatus.PUBLISHED) {
            throw new BusinessRuleException("Course is already published");
        }
        requireNotArchived("An archived course cannot be published");
        if (lessons.isEmpty()) {
            throw new BusinessRuleException("A course without lessons cannot be published");
        }
        status = CourseStatus.PUBLISHED;
    }

    // ---- lessons --------------------------------------------------------------------

    /** Adds a lesson at the end of the course: position = last position + 1. */
    public Lesson addLesson(String title, int durationMinutes) {
        requireNotArchived("Lessons cannot be added to an archived course");
        int nextPosition = lessons.stream().mapToInt(Lesson::getPosition).max().orElse(0) + 1;
        Lesson lesson = new Lesson(this, title, nextPosition, durationMinutes);
        lessons.add(lesson);
        return lesson;
    }

    public void removeLesson(Long lessonId) {
        Lesson lesson = lessons.stream()
                .filter(candidate -> Objects.equals(candidate.getId(), lessonId))
                .findFirst()
                .orElseThrow(() -> NotFoundException.of("Lesson", lessonId));
        requireNotArchived("Lessons cannot be removed from an archived course");
        // Keeps the publish() rule true after publishing: a published course always has lessons.
        if (status == CourseStatus.PUBLISHED && lessons.size() == 1) {
            throw new BusinessRuleException("The last lesson of a published course cannot be removed");
        }
        lessons.remove(lesson);
    }

    // ---- seats ----------------------------------------------------------------------

    public void reserveSeat() {
        if (status != CourseStatus.PUBLISHED) {
            throw new BusinessRuleException("Seats can be reserved only in a published course");
        }
        if (reservedSeats >= capacity) {
            throw new BusinessRuleException("No seats left in course " + id);
        }
        reservedSeats++;
    }

    /** Gives a seat back, e.g. when an enrollment is cancelled or its payment failed. */
    public void releaseSeat() {
        if (reservedSeats == 0) {
            throw new BusinessRuleException("Course " + id + " has no reserved seats to release");
        }
        reservedSeats--;
    }

    public int availableSeats() {
        return capacity - reservedSeats;
    }

    public boolean isOwnedBy(Long userId) {
        return teacherId.equals(userId);
    }

    // ---- getters --------------------------------------------------------------------

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getCategory() {
        return category;
    }

    public Long getTeacherId() {
        return teacherId;
    }

    public Money getPrice() {
        return price;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getReservedSeats() {
        return reservedSeats;
    }

    public CourseStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }

    /** Read-only view: lessons change only through addLesson / removeLesson. */
    public List<Lesson> getLessons() {
        return Collections.unmodifiableList(lessons);
    }

    // ---- helpers --------------------------------------------------------------------

    private void applyDetails(String title, String description, String category, Money price, int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.title = requireText(title, "title");
        this.description = description;
        this.category = requireText(category, "category");
        this.price = Objects.requireNonNull(price, "price");
        this.capacity = capacity;
    }

    private void requireNotArchived(String message) {
        if (status == CourseStatus.ARCHIVED) {
            throw new BusinessRuleException(message);
        }
    }

    static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value.trim();
    }
}
