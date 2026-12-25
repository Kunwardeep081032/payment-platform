package com.paymentplatform.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One line of a wallet's history. CREDIT is money in, DEBIT is money out. */
public record WalletEntry(
        long id, TransactionType type, UUID referenceId, String direction, BigDecimal amount, Instant createdAt) {
}
