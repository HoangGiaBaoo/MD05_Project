package com.hospital.common.messaging;

import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.FixedBackOff;

import java.util.stream.Stream;

@Configuration
public class KafkaConfig {
    /** Service nào cũng khai báo đủ topic (đã có thì thôi), nên khởi động theo thứ tự nào cũng được. */
    @Bean
    KafkaAdmin.NewTopics topics(@Value("${spring.application.name}") String self) {
        return new KafkaAdmin.NewTopics(Stream.of(EventTopics.USER, EventTopics.DOCTOR, EventTopics.APPOINTMENT,
                        EventTopics.EXAMINATION, EventTopics.INVOICE, deadLetterTopic(self))
                .map(name -> TopicBuilder.name(name).partitions(3).replicas(1).build()).toArray(NewTopic[]::new));
    }

    /**
     * Event xử lý lỗi: thử lại sau 1, 2, 4 giây rồi chuyển sang "<service>.dlt" để không chặn các event sau.
     * Riêng lỗi do database hoặc service khác chết thì thử mãi: event không có lỗi gì, đẩy sang DLT là tự đánh mất nó.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<?, ?> template, MeterRegistry metrics,
                                          @Value("${spring.application.name}") String self) {
        var toDeadLetter = new DeadLetterPublishingRecoverer(template,
                (event, error) -> new TopicPartition(deadLetterTopic(self), event.partition()));
        var deadLettered = metrics.counter("events.dead.lettered");
        var backOff = new ExponentialBackOffWithMaxRetries(3);
        backOff.setInitialInterval(1000);
        backOff.setMultiplier(2);
        var handler = new DefaultErrorHandler((event, error) -> {
            toDeadLetter.accept(event, error);
            deadLettered.increment();
        }, backOff);
        handler.setBackOffFunction((event, error) -> dependencyDown(error)
                ? new FixedBackOff(3000, FixedBackOff.UNLIMITED_ATTEMPTS) : null);
        return handler;
    }

    static String deadLetterTopic(String service) {
        return service + ".dlt";
    }

    private static boolean dependencyDown(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof TransientDataAccessException || t instanceof DataAccessResourceFailureException
                    || t instanceof CannotCreateTransactionException || t instanceof NoFallbackAvailableException) return true;
        }
        return false;
    }
}
