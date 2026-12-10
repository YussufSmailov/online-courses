package kz.onlinecourses.enrollment.messaging;

import java.util.LinkedHashMap;
import java.util.Map;
import kz.onlinecourses.common.events.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.springframework.boot.autoconfigure.kafka.DefaultKafkaProducerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

@Configuration(proxyBeanMethods = false)
class KafkaConfig {

    static final int PARTITIONS = 3;
    static final int REPLICAS = 1;

    @Bean
    KafkaAdmin.NewTopics sagaTopics() {
        return new KafkaAdmin.NewTopics(
                topic(Topics.ENROLLMENT_EVENTS),
                topic(Topics.COURSE_EVENTS),
                topic(Topics.PAYMENT_EVENTS),
                topic(Topics.ENROLLMENT_EVENTS + Topics.DLT_SUFFIX),
                topic(Topics.COURSE_EVENTS + Topics.DLT_SUFFIX),
                topic(Topics.PAYMENT_EVENTS + Topics.DLT_SUFFIX));
    }

    private static NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(PARTITIONS).replicas(REPLICAS).build();
    }

    @Bean
    @SuppressWarnings("unchecked")
    DefaultKafkaProducerFactoryCustomizer valueSerializerCustomizer() {
        Map<Class<?>, Serializer<?>> delegates = new LinkedHashMap<>();
        delegates.put(byte[].class, new ByteArraySerializer());
        delegates.put(Object.class, new JsonSerializer<>());
        DelegatingByTypeSerializer valueSerializer = new DelegatingByTypeSerializer(delegates, true);
        return factory -> ((DefaultKafkaProducerFactory<Object, Object>) factory).setValueSerializer(valueSerializer);
    }
}
