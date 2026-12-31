package io.github.baobaoit.baofintech.ledger;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcLedgerRepository implements LedgerRepository {

    private final JdbcClient jdbc;

    JdbcLedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Account findAccount(AccountId id) {
        return jdbc.sql("SELECT type FROM account WHERE id = ?").param(id.value())
                .query((row, number) -> new Account(id, Account.Type.valueOf(row.getString("type"))))
                .optional().orElseThrow(() -> unknown(id));
    }

    // FOR UPDATE would also make deposits wait: their lines check the account through a foreign key.
    @Override
    public Account lockAccount(AccountId id) {
        return jdbc.sql("""
                        SELECT type, current_setting('transaction_isolation') AS isolation
                        FROM account WHERE id = ? FOR NO KEY UPDATE
                        """)
                .param(id.value())
                .query((row, number) -> {
                    requireReadCommitted(row.getString("isolation"));
                    return new Account(id, Account.Type.valueOf(row.getString("type")));
                })
                .optional().orElseThrow(() -> unknown(id));
    }

    // Reads every line of the account, so it gets slower as lines accumulate.
    @Override
    public long balanceOf(Account account) {
        // PostgreSQL would soon share one plan between all accounts. It expects few lines, which is slow for
        // a merchant with many. This works only inside a transaction, and lasts until the transaction ends.
        jdbc.sql("SET LOCAL plan_cache_mode = force_custom_plan").update();
        return jdbc.sql("""
                        SELECT coalesce(sum(amount) FILTER (WHERE side = 'DEBIT'), 0) AS debits,
                               coalesce(sum(amount) FILTER (WHERE side = 'CREDIT'), 0) AS credits
                        FROM ledger_line WHERE account_id = ?
                        """)
                .param(account.id().value())
                .query((row, number) -> account.balance(row.getLong("debits"), row.getLong("credits")))
                .single();
    }

    @Override
    public long heldOf(Account account) {
        return jdbc.sql("""
                        SELECT coalesce(sum(amount), 0) FROM hold
                        WHERE customer_id = ? AND expires_at > clock_timestamp()
                          AND NOT EXISTS (SELECT FROM ledger_transaction WHERE collected_hold_id = hold.id)
                        """)
                .param(account.id().value()).query(Long.class).single();
    }

    @Override
    public long save(LedgerTransaction transaction) {
        long id = jdbc.sql("""
                        INSERT INTO ledger_transaction
                            (type, reason, created_by, reversed_transaction_id, collected_hold_id)
                        VALUES (?, ?, ?, ?, ?) RETURNING id
                        """)
                .params(transaction.type().name(), transaction.reason().value(), transaction.creator().value(),
                        transaction.reversedId(), transaction.collectedHoldId())
                .query(Long.class).single();
        insertLine(id, transaction.debit(), "DEBIT", transaction.amount());
        insertLine(id, transaction.credit(), "CREDIT", transaction.amount());
        return id;
    }

    @Override
    public long save(Hold hold) {
        return jdbc.sql("""
                        INSERT INTO hold (customer_id, merchant_id, amount, reason, created_by, expires_at)
                        VALUES (?, ?, ?, ?, ?, clock_timestamp() + make_interval(days => ?)) RETURNING id
                        """)
                .params(hold.customer().id().value(), hold.merchant().id().value(), hold.amount().value(),
                        hold.reason().value(), hold.creator().value(), Hold.DAYS)
                .query(Long.class).single();
    }

    @Override
    public LedgerTransaction findTransaction(long id) {
        return jdbc.sql("""
                        SELECT t.type, t.reason, t.created_by, t.reversed_transaction_id, t.collected_hold_id,
                               debit.amount, debit.account_id AS debit_id, credit.account_id AS credit_id
                        FROM ledger_transaction t
                        JOIN ledger_line debit ON debit.transaction_id = t.id AND debit.side = 'DEBIT'
                        JOIN ledger_line credit ON credit.transaction_id = t.id AND credit.side = 'CREDIT'
                        WHERE t.id = ?
                        """)
                .param(id)
                .query((row, number) -> new LedgerTransaction(
                        LedgerTransaction.Type.valueOf(row.getString("type")),
                        new Reason(row.getString("reason")), new Creator(row.getString("created_by")),
                        findAccount(new AccountId(row.getLong("debit_id"))),
                        findAccount(new AccountId(row.getLong("credit_id"))),
                        new Amount(row.getLong("amount")), row.getObject("reversed_transaction_id", Long.class),
                        row.getObject("collected_hold_id", Long.class)))
                .optional()
                .orElseThrow(() -> new IllegalArgumentException("transaction does not exist: " + id));
    }

    @Override
    public Hold findHold(HoldId id) {
        return jdbc.sql("SELECT reason, created_by, customer_id, merchant_id, amount FROM hold WHERE id = ?")
                .param(id.value())
                .query((row, number) -> new Hold(
                        new Reason(row.getString("reason")), new Creator(row.getString("created_by")),
                        findAccount(new AccountId(row.getLong("customer_id"))),
                        findAccount(new AccountId(row.getLong("merchant_id"))), new Amount(row.getLong("amount"))))
                .optional().orElseThrow(id::unknown);
    }

    @Override
    public boolean hasEnded(long holdId) {
        return jdbc.sql("SELECT expires_at <= clock_timestamp() FROM hold WHERE id = ?")
                .param(holdId).query(Boolean.class).single();
    }

    @Override
    public boolean isCollected(long holdId) {
        return jdbc.sql("SELECT EXISTS (SELECT FROM ledger_transaction WHERE collected_hold_id = ?)")
                .param(holdId).query(Boolean.class).single();
    }

    @Override
    public boolean isReversed(long transactionId) {
        return jdbc.sql("SELECT EXISTS (SELECT FROM ledger_transaction WHERE reversed_transaction_id = ?)")
                .param(transactionId).query(Boolean.class).single();
    }

    @Override
    public Optional<ProcessedCode> findCode(TransactionCode code) {
        return jdbc.sql("""
                        SELECT type, debit_account_id, credit_account_id, amount,
                               reversed_transaction_id AS reversed_id, transaction_id, hold_id
                        FROM processed_code WHERE sender_id = ? AND code = ?
                        """)
                .params(code.senderId(), code.value()).query(ProcessedCode.class).optional();
    }

    @Override
    public boolean saveCode(TransactionCode code, ProcessedCode processed) {
        return jdbc.sql("""
                        INSERT INTO processed_code
                            (sender_id, code, type, debit_account_id, credit_account_id, amount,
                             reversed_transaction_id, transaction_id, hold_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (sender_id, code) DO NOTHING
                        """)
                .params(code.senderId(), code.value(), processed.type(), processed.debitAccountId(),
                        processed.creditAccountId(), processed.amount(), processed.reversedId(),
                        processed.transactionId(), processed.holdId())
                .update() == 1;
    }

    @Override
    public void completeCode(TransactionCode code, long transactionId) {
        jdbc.sql("UPDATE processed_code SET transaction_id = ? WHERE sender_id = ? AND code = ?")
                .params(transactionId, code.senderId(), code.value()).update();
    }

    // Any stricter level keeps showing the balance from before the wait for the lock.
    private static void requireReadCommitted(String isolation) {
        if (!isolation.equals("read committed")) {
            throw new IllegalStateException("moving money needs READ COMMITTED, not " + isolation);
        }
    }

    private static IllegalArgumentException unknown(AccountId id) {
        return new IllegalArgumentException("account does not exist: " + id.value());
    }

    private void insertLine(long transactionId, Account account, String side, Amount amount) {
        jdbc.sql("INSERT INTO ledger_line (transaction_id, account_id, side, amount) VALUES (?, ?, ?, ?)")
                .params(transactionId, account.id().value(), side, amount.value()).update();
    }
}
