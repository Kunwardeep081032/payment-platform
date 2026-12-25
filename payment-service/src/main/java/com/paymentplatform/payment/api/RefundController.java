package com.paymentplatform.payment.api;

import com.paymentplatform.payment.service.PaymentAccess;
import com.paymentplatform.payment.service.PaymentService;
import com.paymentplatform.payment.service.RefundService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments/{paymentId}/refunds")
public class RefundController {

    private final RefundService refundService;
    private final PaymentService paymentService;
    private final PaymentAccess access;

    /**
     * Receives the refund service, plus the payment service and access rules used to check who is asking.
     * Separate from PaymentController so each controller has a single responsibility.
     */
    public RefundController(RefundService refundService, PaymentService paymentService, PaymentAccess access) {
        this.refundService = refundService;
        this.paymentService = paymentService;
        this.access = access;
    }

    /**
     * Requests a full or partial refund of a completed payment, with an Idempotency-Key like payments.
     * Only the payee may refund. Returns 201, 200 for a repeated key, or 409 if a refund rule refuses it.
     */
    @PostMapping
    public ResponseEntity<RefundResponse> create(
            @PathVariable UUID paymentId,
            @RequestHeader(IdempotentResponses.IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody CreateRefundRequest request) {
        access.checkCanRefund(paymentService.get(paymentId));
        String key = IdempotentResponses.requireValidKey(idempotencyKey);
        return IdempotentResponses.of(refundService.request(paymentId, key, request.toNewRefund()),
                RefundResponse::from, refund -> "/api/payments/" + paymentId + "/refunds/" + refund.getId());
    }

    /**
     * Lists all refunds of a payment, oldest first.
     * Returns 404 if the payment does not exist.
     */
    @GetMapping
    public List<RefundResponse> list(@PathVariable UUID paymentId) {
        access.checkCanView(paymentService.get(paymentId));
        return refundService.list(paymentId).stream().map(RefundResponse::from).toList();
    }

    /**
     * Returns one refund, so clients can poll it until the ledger answers.
     * Returns 404 if it does not exist or belongs to another payment.
     */
    @GetMapping("/{refundId}")
    public RefundResponse get(@PathVariable UUID paymentId, @PathVariable UUID refundId) {
        access.checkCanView(paymentService.get(paymentId));
        return RefundResponse.from(refundService.get(paymentId, refundId));
    }
}
