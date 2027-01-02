package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.awaitility.Awaitility.await;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import io.github.baobaoit.baofintech.card.CardPaymentResult.Accepted;
import io.github.baobaoit.baofintech.card.CardPaymentResult.Refused;
import io.github.baobaoit.baofintech.ledger.LedgerService;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** Not {@code @Transactional}, because a missing transaction in the service would go unnoticed. */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
class CardServiceTest {

    private static final Refused NOT_USABLE = new Refused(Refused.Reason.CARD_NOT_USABLE);
    private static final Refused NO_MONEY = new Refused(Refused.Reason.NOT_ENOUGH_MONEY);

    @Autowired
    CardService cards;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    LedgerService ledger;

    TestAccounts accounts;
    TestCard card;

    @BeforeEach
    void createCard() {
        accounts = TestAccounts.create(jdbc, ledger);
        card = TestCard.create();
        insertCard("card-1", card.publicKey());
    }

    @Test
    void holdsMoneyUntilTooLittleIsAvailable() {
        assertThat(pay("A1", 80_000)).isEqualTo(new Accepted(onlyHold()));
        assertThat(pay("A2", 50_000)).isEqualTo(NO_MONEY);
    }

    @Test
    void refusesALockedCardAndHoldsNothing() {
        lockCard(true);

        assertThat(pay("A1", 80_000)).isEqualTo(NOT_USABLE);
        assertThat(count("hold")).isZero();
    }

    @Test
    void sendingAPaymentAgainReturnsTheFirstAnswerEvenWhenTheCardHasChanged() {
        CardPaymentResult accepted = pay("A1", 80_000);
        lockCard(true);
        pay("A2", 10_000);

        assertThat(pay("A1", 80_000)).isEqualTo(accepted);
        lockCard(false);
        assertThat(pay("A2", 10_000)).isEqualTo(NOT_USABLE);
        assertThat(count("hold")).isEqualTo(1);
    }

    @Test
    void refusesNewPaymentsOfABlockedTerminalButRepeatsItsFirstAnswers() {
        CardPaymentResult accepted = pay("A1", 50_000);
        blockTerminal();

        assertThat(pay("A2", 10_000)).isEqualTo(new Refused(Refused.Reason.TERMINAL_BLOCKED));
        assertThat(pay("A1", 50_000)).isEqualTo(accepted);
        assertThat(count("hold")).isEqualTo(1);
    }

    // Otherwise a payment could still be accepted after the bank told the shop that the terminal is blocked.
    @Test
    void blockingATerminalWaitsForItsPaymentUnderWay() {
        CompletableFuture<Void> blocked = transaction.execute(status -> {
            jdbc.sql("LOCK TABLE hold IN SHARE MODE").update();
            var payment = CompletableFuture.supplyAsync(() -> pay("A1", 50_000));
            await().until(() -> count("pg_locks WHERE NOT granted") == 1);
            var block = CompletableFuture.runAsync(this::blockTerminal);
            await().until(() -> count("pg_locks WHERE NOT granted") == 2);
            return CompletableFuture.allOf(payment, block);
        });
        blocked.join();

        assertThat(count("hold")).isEqualTo(1);
        assertThat(pay("A2", 10_000)).isEqualTo(new Refused(Refused.Reason.TERMINAL_BLOCKED));
    }

    @Test
    void refusesACodeThatWasUsedForAnotherPayment() {
        pay("A1", 80_000);

        assertThatIllegalArgumentException().isThrownBy(() -> pay("A1", 10_000))
                .withMessage("code A1 of terminal-1 was already used for a different payment");
    }

    // One message for all, so that nobody can find out which tokens exist.
    @Test
    void savesNothingUnlessTheCardSignedThePayment() {
        insertCard("card-without-key", null);
        CardPayment forged = payment("A1", "card-1", 80_000);
        CardSignature forgedSignature = TestCard.create().sign(forged);

        for (ThrowingCallable attempt : List.<ThrowingCallable>of(() -> pay(forged, forgedSignature),
                () -> pay("A1", "card-without-key", 80_000), () -> pay("A1", "unknown-card", 80_000))) {
            assertThatIllegalArgumentException().isThrownBy(attempt)
                    .withMessage("card is unknown or the signature is wrong");
        }

        assertThat(pay("A1", 80_000)).isInstanceOf(Accepted.class);
    }

    @Test
    void savesNothingUnlessTheTerminalSentThePayment() {
        CardPayment payment = payment("A1", "card-1", 80_000);
        CardSignature signature = card.sign(payment);
        var signedByTheCardOnly = new SignedPayment(payment, signature, signature.value());

        assertThatExceptionOfType(NotProvenException.class).isThrownBy(() -> cards.pay(signedByTheCardOnly));

        assertThat(count("card_payment")).isZero();
        assertThat(count("hold")).isZero();
    }

    @Test
    void refusesAnOldSignatureUnlessThePaymentHasAnAnswer() {
        CardPayment answered = payment("A1", "card-1", 80_000);
        CardPayment late = payment("A2", "card-1", 10_000);
        CardPaymentResult accepted = pay("A1", 80_000);

        assertThat(pay(answered, card.sign(answered, 310))).isEqualTo(accepted);
        assertThat(pay(late, card.sign(late, 310))).isEqualTo(new Refused(Refused.Reason.SIGNATURE_NOT_RECENT));
    }

    @Test
    void sendingAPaymentTwiceAtTheSameTimeHoldsMoneyOnce() {
        List<CompletableFuture<CardPaymentResult>> answers = transaction.execute(status -> {
            jdbc.sql("LOCK TABLE hold IN SHARE MODE").update();
            var started = List.of(CompletableFuture.supplyAsync(() -> pay("A1", 40_000)),
                    CompletableFuture.supplyAsync(() -> pay("A1", 40_000)));
            await().until(() -> count("pg_locks WHERE NOT granted") == 2);
            return started;
        });

        assertThat(answers).extracting(CompletableFuture::join).containsOnly(new Accepted(onlyHold()));
    }

    // Another request saves an answer for the same code after the money is held and before its answer is saved.
    @Test
    void holdsNothingWhenTheAnswerCannotBeSaved() {
        CompletableFuture<CardPaymentResult> answer = transaction.execute(status -> {
            jdbc.sql("""
                    INSERT INTO card_payment (terminal_id, code, card_token, merchant_id, amount, refusal)
                    VALUES ('terminal-1', 'A1', 'card-1', 7, 1, 'CARD_NOT_USABLE')
                    """).update();
            var started = CompletableFuture.supplyAsync(() -> pay("A1", 80_000));
            await().until(() -> count("pg_locks WHERE NOT granted") == 1);
            return started;
        });

        assertThatExceptionOfType(CompletionException.class).isThrownBy(answer::join)
                .withMessageContaining("already used");
        assertThat(count("hold")).isZero();
    }

    // Cards of different customers do not wait for each other, so the ledger is the one that finds the code taken.
    @Test
    void reportsACodeThatACardOfAnotherCustomerUsesAtTheSameTime() {
        long other = jdbc.sql("INSERT INTO account (type) VALUES ('CUSTOMER') RETURNING id").query(Long.class).single();
        insertCard("card-2", card.publicKey());
        jdbc.sql("UPDATE card SET account_id = ? WHERE token = 'card-2'").param(other).update();

        CompletableFuture<CardPaymentResult> slow = transaction.execute(status -> {
            jdbc.sql("LOCK TABLE hold IN SHARE MODE").update();
            var started = CompletableFuture.supplyAsync(() -> pay("A1", 80_000));
            await().until(() -> count("pg_locks WHERE NOT granted") == 1);
            assertThat(pay("A1", "card-2", 1_000)).isEqualTo(NO_MONEY);
            return started;
        });

        assertThatExceptionOfType(CompletionException.class).isThrownBy(slow::join)
                .withCauseExactlyInstanceOf(CodeAlreadyUsedException.class);
        assertThat(count("hold")).isZero();
    }

    private CardPaymentResult pay(String code, long amount) {
        return pay(code, "card-1", amount);
    }

    private CardPaymentResult pay(String code, String token, long amount) {
        CardPayment payment = payment(code, token, amount);
        return pay(payment, card.sign(payment));
    }

    private CardPaymentResult pay(CardPayment payment, CardSignature signature) {
        return cards.pay(accounts.sign(payment, signature));
    }

    private CardPayment payment(String code, String token, long amount) {
        return new CardPayment("terminal-1", code, new CardToken(token), accounts.merchant(), amount);
    }

    private void insertCard(String token, String publicKey) {
        jdbc.sql("INSERT INTO card (token, account_id, last_day, public_key) VALUES (?, ?, '2099-12-31', ?)")
                .params(token, accounts.customer(), publicKey).update();
    }

    private void lockCard(boolean locked) {
        jdbc.sql("UPDATE card SET locked = ?").param(locked).update();
    }

    private void blockTerminal() {
        jdbc.sql("UPDATE terminal SET blocked = true").update();
    }

    private long onlyHold() {
        return jdbc.sql("SELECT id FROM hold").query(Long.class).single();
    }

    private long count(String rows) {
        return jdbc.sql("SELECT count(*) FROM " + rows).query(Long.class).single();
    }
}
