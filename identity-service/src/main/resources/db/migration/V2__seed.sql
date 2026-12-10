INSERT INTO users (email, password_hash, full_name)
VALUES ('student@onlinecourses.kz', '$2b$10$ZFleEjJDG6KO4HL6zaFqKeAskkGoqLTDOUnYlIxZXB7MplslAJyYu', 'Demo Student'),
       ('teacher@onlinecourses.kz', '$2b$10$XaLbohSi9ncT0pMqKS.lsee/DneQcpfXozigWedljHAKyqeW.Bfc2', 'Demo Teacher'),
       ('admin@onlinecourses.kz', '$2b$10$NtYPFIZP/I0B/NiNT1SsVO/6Lqe3txPOmAprN8eZ0WZssBxUS3tTe', 'Demo Admin');

INSERT INTO user_roles (user_id, role)
SELECT id, 'STUDENT' FROM users WHERE email = 'student@onlinecourses.kz'
UNION ALL
SELECT id, 'TEACHER' FROM users WHERE email = 'teacher@onlinecourses.kz'
UNION ALL
SELECT id, 'ADMIN' FROM users WHERE email = 'admin@onlinecourses.kz';
