package kz.onlinecourses.course.domain;

/**
 * Life cycle of a course: DRAFT -> PUBLISHED -> ARCHIVED.
 * Only a PUBLISHED course is visible in the catalog and accepts enrollments.
 */
public enum CourseStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED
}
