package kz.onlinecourses.payment.domain;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public class PaymentSimulator {

    private final BigDecimal maxAmount;
    private final Set<String> declinedMethods;

    public PaymentSimulator(BigDecimal maxAmount, Collection<String> declinedMethods) {
        this.maxAmount = maxAmount;
        this.declinedMethods = declinedMethods.stream()
                .map(method -> method.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    public PaymentDecision decide(BigDecimal amount, String method) {
        String normalizedMethod = Payment.normalizeMethod(method);
        if (declinedMethods.contains(normalizedMethod)) {
            return PaymentDecision.decline("Card declined");
        }
        if (maxAmount != null && amount.compareTo(maxAmount) > 0) {
            return PaymentDecision.decline("Amount " + amount.toPlainString() + " exceeds the limit of "
                    + maxAmount.toPlainString() + " " + Payment.CURRENCY);
        }
        return PaymentDecision.approve();
    }
}
