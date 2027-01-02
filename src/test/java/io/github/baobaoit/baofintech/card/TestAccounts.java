package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.ledger.AccountId;
import io.github.baobaoit.baofintech.ledger.Amount;
import io.github.baobaoit.baofintech.ledger.Creator;
import io.github.baobaoit.baofintech.ledger.LedgerService;
import io.github.baobaoit.baofintech.ledger.Reason;
import io.github.baobaoit.baofintech.ledger.RequestInfo;
import io.github.baobaoit.baofintech.ledger.TransactionCode;
import io.github.baobaoit.baofintech.signature.TestSigner;
import org.springframework.jdbc.core.simple.JdbcClient;

/** An empty bank, except for a merchant with its key and terminal-1, and a customer who has 100,000. */
record TestAccounts(long customer, long merchant, TestSigner merchantKey, TestSigner terminal) {

    static TestAccounts create(JdbcClient jdbc, LedgerService ledger) {
        jdbc.sql("TRUNCATE account, ledger_transaction CASCADE").update();
        long customer = insert(jdbc, "CUSTOMER");
        RequestInfo deposit = new RequestInfo(
                new TransactionCode("teller-1", "B1"), new Reason("Cash"), new Creator("teller-1"));
        ledger.deposit(deposit, new AccountId(insert(jdbc, "BANK_CASH")), new AccountId(customer), new Amount(100_000));
        TestAccounts accounts = new TestAccounts(
                customer, insert(jdbc, "MERCHANT"), TestSigner.create(), TestSigner.create());
        jdbc.sql("INSERT INTO merchant (account_id, public_key) VALUES (?, ?)")
                .params(accounts.merchant, accounts.merchantKey.publicKey()).update();
        jdbc.sql("INSERT INTO terminal (id, merchant_id, public_key) VALUES ('terminal-1', ?, ?)")
                .params(accounts.merchant, accounts.terminal.publicKey()).update();
        return accounts;
    }

    SignedPayment sign(CardPayment payment, CardSignature signature) {
        return new SignedPayment(payment, signature, terminal.sign(payment.textToSign(signature.signedAt())));
    }

    private static long insert(JdbcClient jdbc, String type) {
        return jdbc.sql("INSERT INTO account (type) VALUES (?) RETURNING id").param(type).query(Long.class).single();
    }
}
