package com.paymentplatform.workers.messaging;

import com.paymentplatform.workers.delivery.DeliveryFailedException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.LoggingProducerListener;
import org.springframework.kafka.support.ProducerListener;
import org.springframework.util.backoff.ExponentialBackOff;
import tools.jackson.core.JacksonException;

/**
 * Kafka error handling for the workers: the same rules as common-lib's MessagingConfig, which the workers cannot
 * use because common-lib needs a database. Given-up deliveries go straight to the dead-letter topic.
 */
@Configuration
class WorkerMessagingConfig {

    /**
     * Retries infrastructure failures (Redis or Kafka down) until they work, so no request is lost.
     * Given-up deliveries and malformed messages go straight to "{topic}-dlt", such as notification.email-dlt.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaOperations<?, ?> kafka) {
        ExponentialBackOff backOff = new ExponentialBackOff(1_000, 2);
        backOff.setMaxInterval(30_000);
        DefaultErrorHandler handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafka), backOff);
        handler.addNotRetryableExceptions(
                DeliveryFailedException.class, JacksonException.class, IllegalArgumentException.class);
        return handler;
    }

    /**
     * Keeps message contents, which hold email addresses and texts, out of the logs when sending fails.
     * Without this, Spring Kafka would log the whole record.
     */
    @Bean
    ProducerListener<Object, Object> kafkaProducerListener() {
        LoggingProducerListener<Object, Object> listener = new LoggingProducerListener<>();
        listener.setIncludeContents(false);
        return listener;
    }
}
