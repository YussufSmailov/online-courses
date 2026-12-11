package kz.onlinecourses.payment.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

@TestConfiguration(proxyBeanMethods = false)
@Import({PostgresContainerConfiguration.class, KafkaContainerConfiguration.class})
public class TestcontainersConfiguration {
}
