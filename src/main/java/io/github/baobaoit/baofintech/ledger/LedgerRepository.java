package io.github.baobaoit.baofintech.ledger;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class LedgerRepository {

    private final JdbcClient jdbc;

    LedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Account findAccount(long id) {
        return jdbc.sql("SELECT id, type FROM account WHERE id = ?")
                .param(id).query(Account.class).single();
    }

    /** Reads every line of the account, so it gets slower as lines accumulate. */
    long balanceOf(Account account) {
        return jdbc.sql("""
                        SELECT coalesce(sum(amount) FILTER (WHERE side = 'DEBIT'), 0) AS debits,
                               coalesce(sum(amount) FILTER (WHERE side = 'CREDIT'), 0) AS credits
                        FROM ledger_line WHERE account_id = ?
                        """)
                .param(account.id())
                .query((row, number) -> account.balance(row.getLong("debits"), row.getLong("credits")))
                .single();
    }
}
