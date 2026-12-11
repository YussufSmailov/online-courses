package kz.onlinecourses.payment.application;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "payment.simulation")
public record PaymentSimulationProperties(
        @DefaultValue("500000") BigDecimal maxAmount,
        @DefaultValue("DECLINED_CARD") List<String> declinedMethods) {
}
