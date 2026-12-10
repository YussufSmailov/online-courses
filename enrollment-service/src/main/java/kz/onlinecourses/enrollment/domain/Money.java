package kz.onlinecourses.enrollment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An amount of money in one currency. Immutable value object: two Money objects
 * with the same amount and currency are equal, there is no id.
 *
 * <p>A record works as a JPA embeddable since Hibernate 6.2: Hibernate calls the
 * canonical constructor, so the checks below also run when a row is loaded.
 * Column names are set where Money is used ({@code @AttributeOverride} in {@link Enrollment}).
 */
@Embeddable
public record Money(
        @Column(nullable = false, precision = 12, scale = 2) BigDecimal amount,
        @Column(nullable = false, length = 3) String currency) {

    private static final Pattern CURRENCY_CODE = Pattern.compile("[A-Z]{3}");

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be negative");
        }
        if (!CURRENCY_CODE.matcher(currency).matches()) {
            throw new IllegalArgumentException("currency must be a 3-letter ISO code, e.g. KZT");
        }
        amount = toTwoDecimals(amount);
    }

    /**
     * 15000 and 15000.00 must be the same price, so we always keep exactly 2 decimals.
     * UNNECESSARY means "never round": 10.555 is rejected instead of silently becoming 10.56.
     */
    private static BigDecimal toTwoDecimals(BigDecimal amount) {
        try {
            return amount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("amount must have at most 2 decimal places");
        }
    }

    public static Money of(String amount, String currency) {
        return new Money(new BigDecimal(amount), currency);
    }
}
