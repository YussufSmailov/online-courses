package kz.onlinecourses.enrollment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void sameAmountWithDifferentScaleIsEqual() {
        assertThat(Money.of("15000", "KZT")).isEqualTo(Money.of("15000.00", "KZT"));
        assertThat(Money.of("15000", "KZT").amount()).isEqualTo(new BigDecimal("15000.00"));
    }

    @Test
    void rejectsNegativeAmount() {
        assertThatThrownBy(() -> Money.of("-1", "KZT")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsMoreThanTwoDecimals() {
        assertThatThrownBy(() -> Money.of("10.555", "KZT")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidCurrency() {
        assertThatThrownBy(() -> Money.of("10", "kzt")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of("10", "TENGE")).isInstanceOf(IllegalArgumentException.class);
    }
}
