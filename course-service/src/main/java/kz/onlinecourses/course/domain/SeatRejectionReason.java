package kz.onlinecourses.course.domain;

public enum SeatRejectionReason {
    COURSE_FULL("No seats left in the course"),
    NOT_PUBLISHED("Seats can be reserved only in a published course");

    private final String message;

    SeatRejectionReason(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
