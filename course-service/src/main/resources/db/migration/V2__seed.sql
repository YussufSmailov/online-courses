-- Demo catalog. teacher_id = 2 is teacher@onlinecourses.kz from the identity-service seed
-- (second row inserted there). Prices in KZT.

INSERT INTO courses (title, description, category, teacher_id, price_amount, price_currency, capacity, status)
VALUES ('Java Fundamentals', 'Syntax, OOP, collections and streams from zero.', 'programming', 2, 25000.00, 'KZT', 30, 'PUBLISHED'),
       ('Spring Boot Workshop', 'Hands-on workshop with a mentor. Only one seat: demo of a full course.', 'programming', 2, 60000.00, 'KZT', 1, 'PUBLISHED'),
       ('SQL for Analysts', 'SELECT, JOIN, GROUP BY and window functions on real data.', 'data', 2, 18000.00, 'KZT', 20, 'PUBLISHED'),
       ('Kafka in Practice', 'Draft: no lessons yet, so it cannot be published.', 'programming', 2, 40000.00, 'KZT', 15, 'DRAFT');

INSERT INTO lessons (course_id, title, position, duration_minutes)
SELECT c.id, l.title, l.position, l.duration_minutes
FROM courses c
         JOIN (VALUES ('Java Fundamentals', 'Variables and types', 1, 45),
                      ('Java Fundamentals', 'Classes and objects', 2, 60),
                      ('Java Fundamentals', 'Collections and streams', 3, 75),
                      ('Spring Boot Workshop', 'Project setup and REST', 1, 90),
                      ('Spring Boot Workshop', 'JPA and Flyway', 2, 90),
                      ('SQL for Analysts', 'SELECT and WHERE', 1, 40),
                      ('SQL for Analysts', 'JOIN and GROUP BY', 2, 50))
    AS l (course_title, title, position, duration_minutes)
              ON l.course_title = c.title;
