package com.paymentplatform.ledger;

import java.math.BigDecimal;
import java.util.UUID;

public record PostedTransaction(UUID id, UUID debitOwnerId, UUID creditOwnerId, BigDecimal amount, String currency) {
}
