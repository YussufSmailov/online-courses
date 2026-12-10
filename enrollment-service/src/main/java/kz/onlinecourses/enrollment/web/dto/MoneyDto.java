package kz.onlinecourses.enrollment.web.dto;

import java.math.BigDecimal;

/** Price in JSON: {"amount": 25000.00, "currency": "KZT"}. The same shape as in course-service. */
public record MoneyDto(BigDecimal amount, String currency) {
}
