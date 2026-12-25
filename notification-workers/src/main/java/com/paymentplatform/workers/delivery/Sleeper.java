package com.paymentplatform.workers.delivery;

import java.time.Duration;

/**
 * Pauses between retries. An interface rather than a direct Thread.sleep, so tests can retry without waiting.
 */
@FunctionalInterface
public interface Sleeper {

    /** The real thing: blocks the current thread. */
    Sleeper THREAD = duration -> Thread.sleep(duration);

    /**
     * Waits for the given time.
     * Throws InterruptedException if the worker is being shut down.
     */
    void sleep(Duration duration) throws InterruptedException;
}
