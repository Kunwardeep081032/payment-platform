package com.paymentplatform.common.messaging;

/**
 * Chooses the Kafka topic for an outbox event. Optional: without a router bean, every event of a service goes to
 * platform.outbox.topic. A service that needs several topics, like notification-service, provides one (strategy).
 */
@FunctionalInterface
public interface OutboxTopicRouter {

    /**
     * Returns the topic for events of this type.
     * Return {@code defaultTopic} for types that need no special routing.
     */
    String topicFor(String eventType, String defaultTopic);
}
