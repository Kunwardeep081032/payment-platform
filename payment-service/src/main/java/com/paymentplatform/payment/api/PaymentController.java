package com.paymentplatform.payment.api;

import com.paymentplatform.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

// TODO when login is added: users may only create payments as payer and read their own payments
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * Receives the payment service.
     * The controller only translates HTTP to service calls and back; it holds no business rules.
     */
    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /**
     * Requests a payment. The client sends a unique Idempotency-Key and reuses it when retrying.
     * Returns 201 with the PENDING payment, or 200 with the existing payment if the key was used before.
     */
    @PostMapping
    public ResponseEntity<PaymentResponse> create(
            @RequestHeader(IdempotentResponses.IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {
        String key = IdempotentResponses.requireValidKey(idempotencyKey);
        return IdempotentResponses.of(paymentService.request(key, request.toNewPayment()),
                PaymentResponse::from, payment -> "/api/payments/" + payment.getId());
    }

    /**
     * Returns a payment, including its status and how much has been refunded.
     * Clients poll this after creating a payment, until the status is COMPLETED or FAILED.
     */
    @GetMapping("/{id}")
    public PaymentResponse get(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.get(id));
    }
}
