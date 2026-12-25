package com.paymentplatform.payment.api;

import com.paymentplatform.common.web.ApiException;
import com.paymentplatform.payment.service.IdempotentResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.util.function.Function;

/** Builds the response to a create request that carries an Idempotency-Key, the same way for every resource. */
final class IdempotentResponses {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";
    private static final int MAX_KEY_LENGTH = 100;

    /**
     * Not meant to be instantiated.
     * This class only holds static helpers.
     */
    private IdempotentResponses() {
    }

    /**
     * Checks the Idempotency-Key header and returns it unchanged, or throws a 400 error.
     * Checked here rather than with annotations on the parameter: those would make Spring validate the whole
     * method, and body errors would lose the per-field "errors" map the shared handler adds.
     */
    static String requireValidKey(String key) {
        if (key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    IDEMPOTENCY_KEY + " must be 1 to " + MAX_KEY_LENGTH + " characters and not blank");
        }
        return key;
    }

    /**
     * Answers 201 Created with a Location header the first time, and 200 OK with Idempotent-Replayed: true on a
     * repeat. The body is the same both times, so a client that lost the first response gets it again.
     */
    static <T, R> ResponseEntity<R> of(IdempotentResult<T> result, Function<T, R> toBody,
                                       Function<T, String> location) {
        R body = toBody.apply(result.value());
        if (result.created()) {
            return ResponseEntity.created(URI.create(location.apply(result.value()))).body(body);
        }
        return ResponseEntity.ok().header(REPLAYED, "true").body(body);
    }
}
