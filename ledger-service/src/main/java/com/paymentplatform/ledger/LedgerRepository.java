package com.paymentplatform.ledger;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Plain SQL rather than JPA, because locking and database-maintained balances are the point here. */
@Repository
public class LedgerRepository {

    private final JdbcClient jdbc;

    public LedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false if this event was already handled. */
    public boolean markProcessed(UUID eventId) {
        return jdbc.sql("INSERT INTO processed_events (event_id) VALUES (:id) ON CONFLICT DO NOTHING")
                .param("id", eventId)
                .update() == 1;
    }

    public void openWallet(UUID ownerId, String currency) {
        jdbc.sql("INSERT INTO accounts (owner_id, currency) VALUES (:ownerId, :currency) ON CONFLICT DO NOTHING")
                .param("ownerId", ownerId)
                .param("currency", currency)
                .update();
    }

    public List<Account> findWallets(UUID ownerId) {
        return jdbc.sql("""
                        SELECT id, owner_id, currency, balance FROM accounts
                        WHERE owner_id = :ownerId AND type = 'USER'
                        ORDER BY currency
                        """)
                .param("ownerId", ownerId)
                .query(Account.class)
                .list();
    }

    /** Locks the accounts until the transaction ends, always in id order so transfers cannot deadlock. */
    public Map<UUID, Account> lockAccounts(String currency, UUID... ownerIds) {
        return jdbc.sql("""
                        SELECT id, owner_id, currency, balance FROM accounts
                        WHERE owner_id IN (:ownerIds) AND currency = :currency
                        ORDER BY id
                        FOR UPDATE
                        """)
                .param("ownerIds", List.of(ownerIds))
                .param("currency", currency)
                .query(Account.class)
                .stream()
                .collect(Collectors.toMap(Account::ownerId, Function.identity()));
    }

    public Optional<PostedTransaction> findTransaction(TransactionType type, UUID referenceId) {
        return jdbc.sql("""
                        SELECT t.id, da.owner_id AS debit_owner_id, ca.owner_id AS credit_owner_id,
                               d.amount, da.currency
                        FROM ledger_transactions t
                        JOIN ledger_entries d ON d.transaction_id = t.id AND d.direction = 'DEBIT'
                        JOIN accounts da ON da.id = d.account_id
                        JOIN ledger_entries c ON c.transaction_id = t.id AND c.direction = 'CREDIT'
                        JOIN accounts ca ON ca.id = c.account_id
                        WHERE t.type = :type AND t.reference_id = :referenceId
                        """)
                .param("type", type.name())
                .param("referenceId", referenceId)
                .query(PostedTransaction.class)
                .optional();
    }

    /** Both accounts must already be locked. The database updates their balances. */
    public void post(TransactionType type, UUID referenceId, UUID originalTransactionId,
                     Account debit, Account credit, BigDecimal amount) {
        UUID transactionId = UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO ledger_transactions (id, type, reference_id, original_transaction_id)
                        VALUES (:id, :type, :referenceId, :originalId)
                        """)
                .param("id", transactionId)
                .param("type", type.name())
                .param("referenceId", referenceId)
                .param("originalId", originalTransactionId)
                .update();
        jdbc.sql("""
                        INSERT INTO ledger_entries (transaction_id, account_id, direction, amount)
                        VALUES (:id, :debit, 'DEBIT', :amount), (:id, :credit, 'CREDIT', :amount)
                        """)
                .param("id", transactionId)
                .param("debit", debit.id())
                .param("credit", credit.id())
                .param("amount", amount)
                .update();
    }

    public List<WalletEntry> findEntries(UUID ownerId, long beforeId, int limit) {
        return jdbc.sql("""
                        SELECT e.id, t.type, t.reference_id, e.direction, e.amount, e.created_at
                        FROM ledger_entries e
                        JOIN ledger_transactions t ON t.id = e.transaction_id
                        JOIN accounts a ON a.id = e.account_id
                        WHERE a.owner_id = :ownerId AND a.type = 'USER' AND e.id < :beforeId
                        ORDER BY e.id DESC
                        LIMIT :limit
                        """)
                .param("ownerId", ownerId)
                .param("beforeId", beforeId)
                .param("limit", limit)
                .query((rs, row) -> new WalletEntry(
                        rs.getLong("id"),
                        TransactionType.valueOf(rs.getString("type")),
                        rs.getObject("reference_id", UUID.class),
                        rs.getString("direction"),
                        rs.getBigDecimal("amount"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
