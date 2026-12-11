package kz.onlinecourses.enrollment.application;

import kz.onlinecourses.enrollment.domain.Enrollment;

public interface SeatReservedHandler {

    void onSeatReserved(Enrollment enrollment);
}
