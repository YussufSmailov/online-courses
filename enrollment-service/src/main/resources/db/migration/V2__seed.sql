-- Demo enrollments of student_id = 1 (student@onlinecourses.kz, first row of the identity-service seed).
-- course_id 1 = 'Java Fundamentals' (25000 KZT), 3 = 'SQL for Analysts' (18000 KZT) from the
-- course-service seed. Course 2 (one seat) is left free for the live demo of the enrollment saga.
--
-- What the demo shows:
--   course 1: an old CANCELLED enrollment and a new ACTIVE one -> closed rows do not block a new
--             enrollment, but a new POST for course 1 now gets 409 (an ACTIVE one is open);
--   course 3: COMPLETED with the full history PENDING -> ACTIVE -> COMPLETED.
--
-- No explicit ids: the identity sequence must stay in sync, otherwise the first real INSERT
-- would collide with id 1. The CTE returns the generated ids, and the history is joined to them
-- by (course_id, status), which is unique inside this seed.

WITH seeded AS (
    INSERT INTO enrollments (student_id, course_id, price_amount, price_currency, status, created_at)
        VALUES (1, 1, 25000.00, 'KZT', 'CANCELLED', TIMESTAMPTZ '2026-11-01 09:00:00+00'),
               (1, 1, 25000.00, 'KZT', 'ACTIVE', TIMESTAMPTZ '2026-11-05 10:00:00+00'),
               (1, 3, 18000.00, 'KZT', 'COMPLETED', TIMESTAMPTZ '2026-10-01 08:00:00+00')
        RETURNING id, course_id, status)
INSERT
INTO enrollment_status_history (enrollment_id, status, changed_at, reason)
SELECT s.id, h.status, h.changed_at, h.reason
FROM seeded s
         JOIN (VALUES (1, 'CANCELLED', 'PENDING', TIMESTAMPTZ '2026-11-01 09:00:00+00', CAST(NULL AS VARCHAR)),
                      (1, 'CANCELLED', 'CANCELLED', TIMESTAMPTZ '2026-11-02 12:30:00+00', 'Chose a later start date'),
                      (1, 'ACTIVE', 'PENDING', TIMESTAMPTZ '2026-11-05 10:00:00+00', NULL),
                      (1, 'ACTIVE', 'ACTIVE', TIMESTAMPTZ '2026-11-05 10:00:05+00', NULL),
                      (3, 'COMPLETED', 'PENDING', TIMESTAMPTZ '2026-10-01 08:00:00+00', NULL),
                      (3, 'COMPLETED', 'ACTIVE', TIMESTAMPTZ '2026-10-01 08:00:04+00', NULL),
                      (3, 'COMPLETED', 'COMPLETED', TIMESTAMPTZ '2026-11-20 18:00:00+00', NULL))
    AS h (course_id, final_status, status, changed_at, reason)
              ON h.course_id = s.course_id AND h.final_status = s.status;
