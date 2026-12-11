package kz.onlinecourses.enrollment.web.dto;

import java.math.BigDecimal;

public record MoneyDto(BigDecimal amount, String currency) {
}
