package com.paymentplatform.ledger;

import com.paymentplatform.common.web.CurrentUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** A user's wallets and their history. Users may only see their own. */
@RestController
@RequestMapping("/api/ledger/wallets/{userId}")
public class WalletController {

    private final LedgerService ledgerService;
    private final CurrentUser currentUser;

    /**
     * Receives the ledger service and the current-user helper used for ownership checks.
     * The controller holds no business rules itself.
     */
    public WalletController(LedgerService ledgerService, CurrentUser currentUser) {
        this.ledgerService = ledgerService;
        this.currentUser = currentUser;
    }

    /**
     * Returns the user's wallets with their balances.
     * Only that user may see them; anyone else gets 403.
     */
    @GetMapping
    public List<WalletResponse> wallets(@PathVariable UUID userId) {
        currentUser.requireSelf(userId);
        return ledgerService.wallets(userId).stream()
                .map(account -> new WalletResponse(account.currency(), account.balance()))
                .toList();
    }

    /** Newest first. For the next page, pass the last id received as {@code before}. */
    @GetMapping("/entries")
    public List<WalletEntry> entries(@PathVariable UUID userId,
                                     @RequestParam(defaultValue = "" + Long.MAX_VALUE) long before,
                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        currentUser.requireSelf(userId);
        return ledgerService.entries(userId, before, limit);
    }

    public record WalletResponse(String currency, BigDecimal balance) {
    }
}
