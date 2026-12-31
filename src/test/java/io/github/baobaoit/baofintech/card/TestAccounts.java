package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.ledger.AccountId;
import io.github.baobaoit.baofintech.ledger.Amount;
import io.github.baobaoit.baofintech.ledger.Creator;
import io.github.baobaoit.baofintech.ledger.LedgerService;
import io.github.baobaoit.baofintech.ledger.Reason;
import io.github.baobaoit.baofintech.ledger.RequestInfo;
import io.github.baobaoit.baofintech.ledger.TransactionCode;
import org.springframework.jdbc.core.simple.JdbcClient;

/** An empty bank, except for a merchant and a customer who has 100,000. */
record TestAccounts(long customer, long merchant) {

    static TestAccounts create(JdbcClient jdbc, LedgerService ledger) {
        jdbc.sql("TRUNCATE account, ledger_transaction CASCADE").update();
        long customer = insert(jdbc, "CUSTOMER");
        RequestInfo deposit = new RequestInfo(
                new TransactionCode("teller-1", "B1"), new Reason("Cash"), new Creator("teller-1"));
        ledger.deposit(deposit, new AccountId(insert(jdbc, "BANK_CASH")), new AccountId(customer), new Amount(100_000));
        return new TestAccounts(customer, insert(jdbc, "MERCHANT"));
    }

    private static long insert(JdbcClient jdbc, String type) {
        return jdbc.sql("INSERT INTO account (type) VALUES (?) RETURNING id").param(type).query(Long.class).single();
    }
}
