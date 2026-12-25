package com.paymentplatform.ledger;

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

// TODO when login is added: users may only see their own wallets
@RestController
@RequestMapping("/api/ledger/wallets/{userId}")
public class WalletController {

    private final LedgerService ledgerService;

    public WalletController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @GetMapping
    public List<WalletResponse> wallets(@PathVariable UUID userId) {
        return ledgerService.wallets(userId).stream()
                .map(account -> new WalletResponse(account.currency(), account.balance()))
                .toList();
    }

    /** Newest first. For the next page, pass the last id received as {@code before}. */
    @GetMapping("/entries")
    public List<WalletEntry> entries(@PathVariable UUID userId,
                                     @RequestParam(defaultValue = "" + Long.MAX_VALUE) long before,
                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return ledgerService.entries(userId, before, limit);
    }

    public record WalletResponse(String currency, BigDecimal balance) {
    }
}
