package kz.onlinecourses.course.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record MoneyDto(
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) @Schema(example = "18000.00") BigDecimal amount,
        @NotNull @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO code, e.g. KZT") @Schema(example = "KZT") String currency) {
}
