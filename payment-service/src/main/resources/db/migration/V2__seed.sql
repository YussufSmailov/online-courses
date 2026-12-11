INSERT INTO payments (enrollment_id, student_id, amount, currency, method, status, failure_reason, created_at)
VALUES (3, 1, 18000.00, 'KZT', 'CARD', 'SUCCEEDED', NULL, TIMESTAMPTZ '2026-10-01 08:00:03+00'),
       (2, 1, 25000.00, 'KZT', 'KASPI', 'SUCCEEDED', NULL, TIMESTAMPTZ '2026-11-05 10:00:04+00');

INSERT INTO certificates (number, enrollment_id, student_id, course_id, issued_at)
VALUES ('OC-2026-000003', 3, 1, 3, TIMESTAMPTZ '2026-11-20 18:00:01+00');
