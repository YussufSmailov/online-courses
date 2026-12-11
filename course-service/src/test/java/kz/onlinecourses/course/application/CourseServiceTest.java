package kz.onlinecourses.course.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import java.util.List;
import java.util.Optional;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.course.domain.Course;
import kz.onlinecourses.course.domain.CourseStatus;
import kz.onlinecourses.course.domain.Money;
import kz.onlinecourses.course.persistence.CourseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class CourseServiceTest {

    private static final Long AUTHOR_ID = 2L;
    private static final Long COURSE_ID = 7L;

    @Mock
    private CourseRepository courses;

    private CourseService service;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new CourseService(courses, new CurrentUser());
        course = Course.draft("Java", "Basics", "programming", AUTHOR_ID, Money.of("25000", "KZT"), 10);
        course.addLesson("Intro", 45);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static void loggedInAs(Long id, String role) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject(String.valueOf(id)).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private void courseExists() {
        when(courses.findWithLessonsById(COURSE_ID)).thenReturn(Optional.of(course));
    }

    @Test
    void createTakesAuthorFromToken() {
        loggedInAs(AUTHOR_ID, "TEACHER");
        when(courses.save(any(Course.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Course created = service.create(new CourseCommand("Spring", null, "programming", Money.of("1", "KZT"), 5));

        assertThat(created.getTeacherId()).isEqualTo(AUTHOR_ID);
        assertThat(created.getStatus()).isEqualTo(CourseStatus.DRAFT);
    }

    @Test
    void authorPublishes() {
        loggedInAs(AUTHOR_ID, "TEACHER");
        courseExists();

        assertThat(service.publish(COURSE_ID).getStatus()).isEqualTo(CourseStatus.PUBLISHED);
    }

    @Test
    void adminPublishesSomeoneElsesCourse() {
        loggedInAs(3L, "ADMIN");
        courseExists();

        assertThat(service.publish(COURSE_ID).getStatus()).isEqualTo(CourseStatus.PUBLISHED);
    }

    @Test
    void otherTeacherCannotChangePublishedCourse() {
        course.publish();
        loggedInAs(5L, "TEACHER");
        courseExists();

        assertThatThrownBy(() -> service.update(COURSE_ID,
                new CourseCommand("Hacked", null, "programming", Money.of("1", "KZT"), 10)))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.addLesson(COURSE_ID, "Extra", 10))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThat(course.getTitle()).isEqualTo("Java");
        assertThat(course.getLessons()).hasSize(1);
    }

    @Test
    void otherTeacherChangingSomeoneElsesDraftIsNotFound() {
        loggedInAs(5L, "TEACHER");
        courseExists();

        assertThatThrownBy(() -> service.publish(COURSE_ID)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.addLesson(COURSE_ID, "Extra", 10)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.removeLesson(COURSE_ID, 1L)).isInstanceOf(NotFoundException.class);
        assertThat(course.getStatus()).isEqualTo(CourseStatus.DRAFT);
        assertThat(course.getLessons()).hasSize(1);
    }

    @Nested
    class GetDraft {

        @Test
        void studentGetsNotFound() {
            loggedInAs(1L, "STUDENT");
            courseExists();

            assertThatThrownBy(() -> service.get(COURSE_ID)).isInstanceOf(NotFoundException.class);
        }

        @Test
        void otherTeacherGetsNotFound() {
            loggedInAs(5L, "TEACHER");
            courseExists();

            assertThatThrownBy(() -> service.get(COURSE_ID)).isInstanceOf(NotFoundException.class);
        }

        @Test
        void authorSeesDraftWithLessons() {
            loggedInAs(AUTHOR_ID, "TEACHER");
            courseExists();

            assertThat(service.get(COURSE_ID).getLessons()).hasSize(1);
        }

        @Test
        void adminSeesDraft() {
            loggedInAs(3L, "ADMIN");
            courseExists();

            assertThat(service.get(COURSE_ID)).isSameAs(course);
        }

        @Test
        void studentSeesPublishedCourse() {
            course.publish();
            loggedInAs(1L, "STUDENT");
            courseExists();

            assertThat(service.get(COURSE_ID)).isSameAs(course);
        }
    }

    @Test
    void missingCourseIsNotFoundBeforeOwnershipCheck() {
        loggedInAs(5L, "TEACHER");
        when(courses.findWithLessonsById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.publish(99L)).isInstanceOf(NotFoundException.class);
    }

    @Nested
    class SearchVisibility {

        @Mock
        private Root<Course> root;

        @Mock
        private CriteriaQuery<?> query;

        @Mock
        private CriteriaBuilder cb;

        @Mock
        private Path<Object> statusPath;

        @Mock
        private Path<Object> teacherPath;

        @SuppressWarnings("unchecked")
        private void search(CourseStatus requestedStatus) {
            when(courses.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
            doReturn(statusPath).when(root).get("status");
            lenient().doReturn(teacherPath).when(root).get("teacherId");

            service.search(new CourseSearchCriteria(null, null, requestedStatus), PageRequest.of(0, 20));

            ArgumentCaptor<Specification<Course>> spec = ArgumentCaptor.forClass(Specification.class);
            verify(courses).findAll(spec.capture(), any(Pageable.class));
            spec.getValue().toPredicate(root, query, cb);
        }

        @Test
        void studentAskingForDraftsStillGetsOnlyPublished() {
            loggedInAs(1L, "STUDENT");

            search(CourseStatus.DRAFT);

            verify(cb).equal(statusPath, CourseStatus.DRAFT);
            verify(cb).equal(statusPath, CourseStatus.PUBLISHED);
            verify(cb, never()).equal(eq(teacherPath), any(Object.class));
        }

        @Test
        void teacherSeesPublishedOrOwnDrafts() {
            loggedInAs(AUTHOR_ID, "TEACHER");

            search(CourseStatus.DRAFT);

            verify(cb, times(2)).equal(statusPath, CourseStatus.DRAFT);
            verify(cb).equal(statusPath, CourseStatus.PUBLISHED);
            verify(cb).equal(teacherPath, AUTHOR_ID);
        }

        @Test
        void adminSeesAnyStatus() {
            loggedInAs(3L, "ADMIN");

            search(CourseStatus.DRAFT);

            verify(cb).equal(statusPath, CourseStatus.DRAFT);
            verify(cb, never()).equal(statusPath, CourseStatus.PUBLISHED);
            verify(cb, never()).equal(eq(teacherPath), any(Object.class));
        }

        @Test
        void withoutStatusEveryoneGetsPublishedByDefault() {
            loggedInAs(3L, "ADMIN");

            search(null);

            verify(cb).equal(statusPath, CourseStatus.PUBLISHED);
            verify(cb, never()).equal(statusPath, CourseStatus.DRAFT);
        }
    }
}
