package io.github.baobaoit.baofintech.ledger;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcLedgerRepository implements LedgerRepository {

    private final JdbcClient jdbc;

    JdbcLedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Account findAccount(long id) {
        return readAccount("SELECT id, type FROM account WHERE id = ?", id);
    }

    // FOR UPDATE would also make deposits wait: their lines check the account through a foreign key.
    @Override
    public Account lockAccount(long id) {
        return readAccount("SELECT id, type FROM account WHERE id = ? FOR NO KEY UPDATE", id);
    }

    // Reads every line of the account, so it gets slower as lines accumulate.
    @Override
    public long balanceOf(Account account) {
        return jdbc.sql("""
                        SELECT coalesce(sum(amount) FILTER (WHERE side = 'DEBIT'), 0) AS debits,
                               coalesce(sum(amount) FILTER (WHERE side = 'CREDIT'), 0) AS credits
                        FROM ledger_line WHERE account_id = ?
                        """)
                .param(account.id())
                .query((row, number) -> account.balance(row.getLong("debits"), row.getLong("credits")))
                .single();
    }

    @Override
    public long save(LedgerTransaction transaction) {
        long id = jdbc.sql("INSERT INTO ledger_transaction (type, reason, created_by) VALUES (?, ?, ?) RETURNING id")
                .params(transaction.type().name(), transaction.reason(), transaction.createdBy())
                .query(Long.class).single();
        insertLine(id, transaction.debit(), "DEBIT", transaction.amount());
        insertLine(id, transaction.credit(), "CREDIT", transaction.amount());
        return id;
    }

    private Account readAccount(String sql, long id) {
        return jdbc.sql(sql).param(id).query(Account.class).optional()
                .orElseThrow(() -> new IllegalArgumentException("account does not exist: " + id));
    }

    private void insertLine(long transactionId, Account account, String side, long amount) {
        jdbc.sql("INSERT INTO ledger_line (transaction_id, account_id, side, amount) VALUES (?, ?, ?, ?)")
                .params(transactionId, account.id(), side, amount).update();
    }
}
