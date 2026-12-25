package com.paymentplatform.ledger;

import com.paymentplatform.common.web.CurrentUser;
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

/**
 * Adds test money. Only exists in the "local" and "demo" profiles, because it creates money from nothing.
 * "demo" is for running the platform in Docker with login on: users may then only top up their own wallet.
 */
@RestController
@Profile("local | demo")
public class TopUpController {

    private final LedgerService ledgerService;
    private final CurrentUser currentUser;

    /**
     * Receives the ledger service and the current-user helper used for the ownership check.
     * The controller holds no business rules itself.
     */
    public TopUpController(LedgerService ledgerService, CurrentUser currentUser) {
        this.ledgerService = ledgerService;
        this.currentUser = currentUser;
    }

    /**
     * Adds money to the user's wallet; repeating a request id has no further effect.
     * With login on, users may only top up their own wallet.
     */
    @PostMapping("/api/ledger/top-ups")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void topUp(@Valid @RequestBody TopUpRequest request) {
        currentUser.requireSelf(request.userId());
        ledgerService.topUp(request.requestId(), request.userId(), request.amount());
    }

    public record TopUpRequest(
            @NotNull UUID requestId,
            @NotNull UUID userId,
            @NotNull @Positive @DecimalMax("100000") @Digits(integer = 6, fraction = 2) BigDecimal amount) {
    }
}
