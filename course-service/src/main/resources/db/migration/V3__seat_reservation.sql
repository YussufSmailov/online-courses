CREATE TABLE seat_reservation
(
    enrollment_id    BIGINT      NOT NULL PRIMARY KEY,
    course_id        BIGINT      NOT NULL REFERENCES courses (id),
    status           VARCHAR(20) NOT NULL,
    rejection_reason VARCHAR(30),
    CONSTRAINT ck_seat_reservation_status CHECK (status IN ('RESERVED', 'RELEASED', 'REJECTED')),
    CONSTRAINT ck_seat_reservation_reason CHECK ((status = 'REJECTED') = (rejection_reason IS NOT NULL))
);

CREATE INDEX ix_seat_reservation_course_id ON seat_reservation (course_id);
