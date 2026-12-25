package com.paymentplatform.events;

/** One topic per publishing service, so events about the same thing stay in order. */
public final class Topics {

    public static final String USER = "user.events";
    public static final String PAYMENT = "payment.events";
    public static final String LEDGER = "ledger.events";
    public static final String NOTIFICATION = "notification.events";

    /** One topic per delivery channel, each read by its own notification worker. */
    public static final String NOTIFICATION_EMAIL = "notification.email";
    public static final String NOTIFICATION_SMS = "notification.sms";
    public static final String NOTIFICATION_PUSH = "notification.push";

    /** Delivery reports from the notification workers, read by notification-service. */
    public static final String NOTIFICATION_DELIVERY = "notification.delivery";

    /**
     * Not meant to be instantiated.
     * This class only holds topic names.
     */
    private Topics() {
    }
}
