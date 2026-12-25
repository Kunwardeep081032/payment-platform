package com.paymentplatform.events;

/**
 * Names of the Kafka headers every event carries. Shared here, without any Kafka dependency, so services that
 * cannot use common-lib, such as notification-workers, read and write the same headers.
 */
public final class EventHeaders {

    /** Unique id of the event; consumers use it to ignore redeliveries. */
    public static final String ID = "event-id";
    /** Type of the event, such as payment.completed; consumers pick a handler by it. */
    public static final String TYPE = "event-type";

    /**
     * Not meant to be instantiated.
     * This class only holds header names.
     */
    private EventHeaders() {
    }
}
