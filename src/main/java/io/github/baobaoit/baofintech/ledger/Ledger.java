package io.github.baobaoit.baofintech.ledger;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Ledger {

    private final JdbcClient jdbc;

    Ledger(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Does not check the balance yet, and posting twice moves the money twice.
     *
     * @return the id of the new transaction
     * @throws org.springframework.dao.DataIntegrityViolationException if an account does not exist
     *     or the amount is not positive
     */
    @Transactional
    public long post(Posting posting) {
        long transactionId = jdbc.sql("""
                        INSERT INTO ledger_transaction (type, reason, created_by)
                        VALUES (?, ?, ?) RETURNING id
                        """)
                .params(posting.type().name(), posting.reason(), posting.createdBy())
                .query(Long.class).single();
        insertLine(transactionId, posting.debitAccountId(), "DEBIT", posting.amount());
        insertLine(transactionId, posting.creditAccountId(), "CREDIT", posting.amount());
        return transactionId;
    }

    /**
     * Adds up every line of the account, so it gets slower as lines accumulate.
     *
     * @return whole VND. A debit raises the bank's cash and lowers any other account.
     * @throws org.springframework.dao.EmptyResultDataAccessException if the account does not exist
     */
    public long balanceOf(long accountId) {
        return jdbc.sql("""
                        SELECT coalesce(sum(CASE WHEN (line.side = 'DEBIT') = (account.type = 'BANK_CASH')
                                                 THEN line.amount ELSE -line.amount END), 0)
                        FROM account LEFT JOIN ledger_line line ON line.account_id = account.id
                        WHERE account.id = ?
                        GROUP BY account.id
                        """)
                .param(accountId).query(Long.class).single();
    }

    private void insertLine(long transactionId, long accountId, String side, long amount) {
        jdbc.sql("INSERT INTO ledger_line (transaction_id, account_id, side, amount) VALUES (?, ?, ?, ?)")
                .params(transactionId, accountId, side, amount).update();
    }
}
