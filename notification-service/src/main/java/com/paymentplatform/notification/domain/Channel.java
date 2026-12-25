package com.paymentplatform.notification.domain;

/** How a notification reaches the user. Each channel has its own Kafka topic and worker. */
public enum Channel {
    EMAIL,
    SMS,
    PUSH
}
