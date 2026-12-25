package com.paymentplatform.ledger;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.UUID;

/** Adds test money. Only exists in the "local" profile, because it creates money from nothing. */
@RestController
@Profile("local")
public class TopUpController {

    private final LedgerService ledgerService;

    public TopUpController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @PostMapping("/api/ledger/top-ups")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void topUp(@Valid @RequestBody TopUpRequest request) {
        ledgerService.topUp(request.requestId(), request.userId(), request.amount());
    }

    public record TopUpRequest(
            @NotNull UUID requestId,
            @NotNull UUID userId,
            @NotNull @Positive @DecimalMax("100000") @Digits(integer = 6, fraction = 2) BigDecimal amount) {
    }
}
