package kz.onlinecourses.enrollment.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

public record MoneyDto(
        @Schema(example = "18000.00") BigDecimal amount,
        @Schema(example = "KZT") String currency) {
}
