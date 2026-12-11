package kz.onlinecourses.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.onlinecourses.common.events.EnrollmentCompleted;
import kz.onlinecourses.common.events.PaymentFailed;
import kz.onlinecourses.common.events.PaymentRequested;
import kz.onlinecourses.common.events.PaymentSucceeded;
import kz.onlinecourses.common.events.Topics;
import kz.onlinecourses.payment.domain.PaymentStatus;
import kz.onlinecourses.payment.persistence.CertificateRepository;
import kz.onlinecourses.payment.persistence.PaymentRepository;
import kz.onlinecourses.payment.support.AbstractIntegrationTest;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.testcontainers.kafka.KafkaContainer;

class PaymentSagaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private CertificateRepository certificates;

    @Autowired
    private KafkaContainer kafka;

    private void send(Long enrollmentId, Object event) {
        kafkaTemplate.send(Topics.ENROLLMENT_EVENTS, String.valueOf(enrollmentId), event);
    }

    private static PaymentRequested paymentRequested(Long enrollmentId, String method) {
        return new PaymentRequested(UUID.randomUUID(), Instant.now(), enrollmentId, 77L, new BigDecimal("25000"), method);
    }

    private ConsumerRecord<String, Object> answerFor(Consumer<String, Object> consumer, Long enrollmentId) {
        String key = String.valueOf(enrollmentId);
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            for (ConsumerRecord<String, Object> record : consumer.poll(Duration.ofMillis(500))) {
                if (key.equals(record.key())) {
                    return record;
                }
            }
        }
        throw new AssertionError("No answer on " + Topics.PAYMENT_EVENTS + " for enrollment " + enrollmentId);
    }

    private Consumer<String, Object> paymentEventsConsumer() {
        Map<String, Object> props = KafkaTestUtils.consumerProps(kafka.getBootstrapServers(), "test-" + UUID.randomUUID(), "false");
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "kz.onlinecourses.common.events");
        Consumer<String, Object> consumer = new DefaultKafkaConsumerFactory<String, Object>(
                props, new StringDeserializer(), new JsonDeserializer<>()).createConsumer();
        consumer.subscribe(List.of(Topics.PAYMENT_EVENTS));
        return consumer;
    }

    @Test
    void approvedPaymentAnswersPaymentSucceededWithEnrollmentIdAsKey() {
        try (Consumer<String, Object> consumer = paymentEventsConsumer()) {
            send(2001L, paymentRequested(2001L, "CARD"));

            ConsumerRecord<String, Object> answer = answerFor(consumer, 2001L);

            assertThat(answer.value()).isInstanceOfSatisfying(PaymentSucceeded.class, event -> {
                assertThat(event.enrollmentId()).isEqualTo(2001L);
                assertThat(event.paymentId()).isEqualTo(payments.findByEnrollmentId(2001L).orElseThrow().getId());
            });
        }
    }

    @Test
    void declinedPaymentAnswersPaymentFailedWithReason() {
        try (Consumer<String, Object> consumer = paymentEventsConsumer()) {
            send(2002L, paymentRequested(2002L, "DECLINED_CARD"));

            ConsumerRecord<String, Object> answer = answerFor(consumer, 2002L);

            assertThat(answer.value()).isInstanceOfSatisfying(PaymentFailed.class,
                    event -> assertThat(event.reason()).isEqualTo("Card declined"));
            assertThat(payments.findByEnrollmentId(2002L).orElseThrow().getStatus()).isEqualTo(PaymentStatus.FAILED);
        }
    }

    @Test
    void repeatedRequestChargesOnlyOnce() {
        PaymentRequested request = paymentRequested(2003L, "CARD");
        send(2003L, request);
        send(2003L, request);

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(payments.findByEnrollmentId(2003L)).isPresent());

        await().pollDelay(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(payments.findAll()).filteredOn(payment -> payment.getEnrollmentId().equals(2003L)).hasSize(1));
    }

    @Test
    void completedEnrollmentGetsACertificate() {
        send(2004L, new EnrollmentCompleted(UUID.randomUUID(), Instant.parse("2026-12-11T10:00:00Z"), 2004L, 77L, 2L));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(certificates.findByNumber("OC-2026-002004")).isPresent());
    }
}
