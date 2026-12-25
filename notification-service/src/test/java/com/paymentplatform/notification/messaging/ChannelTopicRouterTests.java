package com.paymentplatform.notification.messaging;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A plain unit test: the router is a pure function, so it needs no Spring context or database. */
class ChannelTopicRouterTests {

    private final ChannelTopicRouter router = new ChannelTopicRouter();

    /**
     * Each channel's request event goes to that channel's topic.
     * So the email worker never sees SMS requests and so on.
     */
    @Test
    void sendsRequestsToTheirChannelTopic() {
        assertThat(router.topicFor(NotificationRequestedEvent.EMAIL_TYPE, "default")).isEqualTo("notification.email");
        assertThat(router.topicFor(NotificationRequestedEvent.SMS_TYPE, "default")).isEqualTo("notification.sms");
        assertThat(router.topicFor(NotificationRequestedEvent.PUSH_TYPE, "default")).isEqualTo("notification.push");
    }

    /**
     * Any other event type keeps the service's default topic.
     * So future events, such as delivery reports, need no routing change.
     */
    @Test
    void keepsOtherEventsOnTheDefaultTopic() {
        assertThat(router.topicFor("notification.sent", "notification.events")).isEqualTo("notification.events");
    }
}
