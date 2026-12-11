package kz.onlinecourses.payment.domain;

public record PaymentDecision(boolean approved, String reason) {

    public static PaymentDecision approve() {
        return new PaymentDecision(true, null);
    }

    public static PaymentDecision decline(String reason) {
        return new PaymentDecision(false, reason);
    }
}
