package com.paymentplatform.notification.domain;

/** PENDING until a worker reports back; then SENT, or FAILED once the worker gives up. */
public enum DeliveryStatus {
    PENDING,
    SENT,
    FAILED
}
