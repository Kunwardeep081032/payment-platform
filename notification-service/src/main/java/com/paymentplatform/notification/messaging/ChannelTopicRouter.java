package com.paymentplatform.notification.messaging;

import com.paymentplatform.common.messaging.OutboxTopicRouter;
import org.springframework.stereotype.Component;

/**
 * Sends each notification request to its channel's topic, so each worker only receives what it can deliver.
 * The shared OutboxPublisher picks this bean up; any other event goes to notification.events as before.
 */
@Component
class ChannelTopicRouter implements OutboxTopicRouter {

    /**
     * Returns the channel topic for a notification request, or the default topic for anything else.
     * Called by the outbox publisher for every event it sends.
     */
    @Override
    public String topicFor(String eventType, String defaultTopic) {
        return ChannelRoute.forEventType(eventType).map(route -> route.topic).orElse(defaultTopic);
    }
}
