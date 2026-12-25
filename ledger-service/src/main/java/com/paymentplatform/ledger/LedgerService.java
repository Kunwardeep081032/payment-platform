package com.paymentplatform.ledger;

import com.paymentplatform.common.messaging.Outbox;
import com.paymentplatform.common.web.ApiException;
import com.paymentplatform.events.PaymentCompletedEvent;
import com.paymentplatform.events.PaymentFailedEvent;
import com.paymentplatform.events.PaymentRequestedEvent;
import com.paymentplatform.events.RefundCompletedEvent;
import com.paymentplatform.events.RefundFailedEvent;
import com.paymentplatform.events.RefundRequestedEvent;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The only place money moves. */
@Service
public class LedgerService {

    static final String DEFAULT_CURRENCY = "INR";
    /** Seeded by migration V2. The other side of every top-up. */
    private static final UUID SYSTEM_OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String INSUFFICIENT_FUNDS = "Insufficient funds";

    private final LedgerRepository ledger;
    private final Outbox outbox;

    public LedgerService(LedgerRepository ledger, Outbox outbox) {
        this.ledger = ledger;
        this.outbox = outbox;
    }

    @Transactional
    public void openWallet(UUID userId) {
        ledger.openWallet(userId, DEFAULT_CURRENCY);
    }

    @Transactional(readOnly = true)
    public List<Account> wallets(UUID userId) {
        List<Account> wallets = ledger.findWallets(userId);
        if (wallets.isEmpty()) {
            throw walletNotFound(userId);
        }
        return wallets;
    }

    @Transactional(readOnly = true)
    public List<WalletEntry> entries(UUID userId, long beforeId, int limit) {
        wallets(userId);
        return ledger.findEntries(userId, beforeId, limit);
    }

    /** Repeating a request id has no further effect. */
    @Transactional
    public void topUp(UUID requestId, UUID userId, BigDecimal amount) {
        Map<UUID, Account> accounts = ledger.lockAccounts(DEFAULT_CURRENCY, SYSTEM_OWNER, userId);
        Account wallet = accounts.get(userId);
        if (wallet == null || userId.equals(SYSTEM_OWNER)) {
            throw walletNotFound(userId);
        }
        Optional<PostedTransaction> existing = ledger.findTransaction(TransactionType.TOP_UP, requestId);
        if (existing.isPresent()) {
            if (!existing.get().creditOwnerId().equals(userId) || existing.get().amount().compareTo(amount) != 0) {
                throw new ApiException(HttpStatus.CONFLICT, "This request id was used for a different top-up");
            }
            return;
        }
        ledger.post(TransactionType.TOP_UP, requestId, null, accounts.get(SYSTEM_OWNER), wallet, amount);
    }

    /** Moves the money and reports payment.completed, or reports payment.failed. */
    @Transactional
    public void pay(PaymentRequestedEvent payment) {
        Map<UUID, Account> accounts =
                ledger.lockAccounts(payment.currency(), payment.payerId(), payment.payeeId());
        Account payer = accounts.get(payment.payerId());
        Account payee = accounts.get(payment.payeeId());

        String problem = null;
        if (payer == null || payment.payerId().equals(SYSTEM_OWNER)) {
            problem = "Payer has no " + payment.currency() + " wallet";
        } else if (payee == null || payment.payeeId().equals(SYSTEM_OWNER)) {
            problem = "Payee has no " + payment.currency() + " wallet";
        } else if (payer.balance().compareTo(payment.amount()) < 0) {
            problem = INSUFFICIENT_FUNDS;
        }

        if (problem != null) {
            outbox.add(PaymentFailedEvent.TYPE, payment.paymentId(), new PaymentFailedEvent(
                    payment.paymentId(), payment.payerId(), payment.payeeId(), payment.amount(), payment.currency(),
                    problem));
            return;
        }
        ledger.post(TransactionType.PAYMENT, payment.paymentId(), null, payer, payee, payment.amount());
        outbox.add(PaymentCompletedEvent.TYPE, payment.paymentId(), new PaymentCompletedEvent(
                payment.paymentId(), payment.payerId(), payment.payeeId(), payment.amount(), payment.currency()));
    }

    /** Returns money from the payee to the payer. payment-service limits the total refunded per payment. */
    @Transactional
    public void refund(RefundRequestedEvent refund) {
        Optional<PostedTransaction> found = ledger.findTransaction(TransactionType.PAYMENT, refund.paymentId());
        if (found.isEmpty()) {
            refundFailed(refund, "Payment was never completed");
            return;
        }
        PostedTransaction payment = found.get();
        UUID payerId = payment.debitOwnerId();
        UUID payeeId = payment.creditOwnerId();
        Map<UUID, Account> accounts = ledger.lockAccounts(payment.currency(), payerId, payeeId);
        if (accounts.get(payeeId).balance().compareTo(refund.amount()) < 0) {
            refundFailed(refund, INSUFFICIENT_FUNDS);
            return;
        }
        ledger.post(TransactionType.REFUND, refund.refundId(), payment.id(),
                accounts.get(payeeId), accounts.get(payerId), refund.amount());
        outbox.add(RefundCompletedEvent.TYPE, refund.paymentId(), new RefundCompletedEvent(
                refund.refundId(), refund.paymentId(), payerId, payeeId, refund.amount(), payment.currency()));
    }

    private void refundFailed(RefundRequestedEvent refund, String reason) {
        outbox.add(RefundFailedEvent.TYPE, refund.paymentId(),
                new RefundFailedEvent(refund.refundId(), refund.paymentId(), refund.amount(), reason));
    }

    private static ApiException walletNotFound(UUID userId) {
        return new ApiException(HttpStatus.NOT_FOUND, "User " + userId + " has no wallet");
    }
}
