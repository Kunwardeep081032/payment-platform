package com.paymentplatform.workers.delivery;

import java.util.Map;
import java.util.Optional;

/**
 * The fully decorated sender for each channel, keyed by the channel name in the request (EMAIL, SMS, PUSH).
 * Built by SenderConfig; the worker only looks senders up here.
 */
public record Senders(Map<String, NotificationSender> byChannel) {

    /**
     * Returns the sender for a channel, if there is one.
     * Empty for a channel this worker does not know, which the worker treats as a bad request.
     */
    public Optional<NotificationSender> forChannel(String channel) {
        return Optional.ofNullable(byChannel.get(channel));
    }
}
