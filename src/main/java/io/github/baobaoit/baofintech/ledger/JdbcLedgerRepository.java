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
        return readAccount("SELECT type FROM account WHERE id = ?", id);
    }

    // FOR UPDATE would also make deposits wait: their lines check the account through a foreign key.
    @Override
    public Account lockAccount(AccountId id) {
        return readAccount("SELECT type FROM account WHERE id = ? FOR NO KEY UPDATE", id);
    }

    // Reads every line of the account, so it gets slower as lines accumulate.
    @Override
    public long balanceOf(Account account) {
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
    public long save(LedgerTransaction transaction) {
        long id = jdbc.sql("INSERT INTO ledger_transaction (type, reason, created_by) VALUES (?, ?, ?) RETURNING id")
                .params(transaction.type().name(), transaction.reason().value(), transaction.creator().value())
                .query(Long.class).single();
        insertLine(id, transaction.debit(), "DEBIT", transaction.amount());
        insertLine(id, transaction.credit(), "CREDIT", transaction.amount());
        return id;
    }

    @Override
    public Optional<ProcessedCode> findCode(TransactionCode code) {
        return jdbc.sql("""
                        SELECT type, debit_account_id, credit_account_id, amount, transaction_id
                        FROM processed_code WHERE sender_id = ? AND code = ?
                        """)
                .params(code.senderId(), code.value()).query(ProcessedCode.class).optional();
    }

    @Override
    public boolean saveCode(TransactionCode code, ProcessedCode processed) {
        return jdbc.sql("""
                        INSERT INTO processed_code
                            (sender_id, code, type, debit_account_id, credit_account_id, amount, transaction_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (sender_id, code) DO NOTHING
                        """)
                .params(code.senderId(), code.value(), processed.type().name(), processed.debitAccountId(),
                        processed.creditAccountId(), processed.amount(), processed.transactionId())
                .update() == 1;
    }

    @Override
    public void completeCode(TransactionCode code, long transactionId) {
        jdbc.sql("UPDATE processed_code SET transaction_id = ? WHERE sender_id = ? AND code = ?")
                .params(transactionId, code.senderId(), code.value()).update();
    }

    private Account readAccount(String sql, AccountId id) {
        return jdbc.sql(sql).param(id.value())
                .query((row, number) -> new Account(id, Account.Type.valueOf(row.getString("type")))).optional()
                .orElseThrow(() -> new IllegalArgumentException("account does not exist: " + id.value()));
    }

    private void insertLine(long transactionId, Account account, String side, Amount amount) {
        jdbc.sql("INSERT INTO ledger_line (transaction_id, account_id, side, amount) VALUES (?, ?, ?, ?)")
                .params(transactionId, account.id().value(), side, amount.value()).update();
    }
}
