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

    @BeforeEach
    void createCard() {
        accounts = TestAccounts.create(jdbc, ledger);
        jdbc.sql("INSERT INTO card (token, account_id, last_day) VALUES ('card-1', ?, '2099-12-31')")
                .param(accounts.customer()).update();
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
    void refusesACodeThatWasUsedForAnotherPayment() {
        pay("A1", 80_000);

        assertThatIllegalArgumentException().isThrownBy(() -> pay("A1", 10_000))
                .withMessage("code A1 of terminal-1 was already used for a different payment");
    }

    @Test
    void savesNothingForAnUnknownCard() {
        assertThatIllegalArgumentException().isThrownBy(() -> pay("A1", "card-2", 80_000))
                .withMessage("card is unknown");

        assertThat(pay("A1", 80_000)).isInstanceOf(Accepted.class);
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

    private CardPaymentResult pay(String code, long amount) {
        return pay(code, "card-1", amount);
    }

    private CardPaymentResult pay(String code, String token, long amount) {
        return cards.pay(new CardPayment("terminal-1", code, new CardToken(token), accounts.merchant(), amount));
    }

    private void lockCard(boolean locked) {
        jdbc.sql("UPDATE card SET locked = ?").param(locked).update();
    }

    private long onlyHold() {
        return jdbc.sql("SELECT id FROM hold").query(Long.class).single();
    }

    private long count(String rows) {
        return jdbc.sql("SELECT count(*) FROM " + rows).query(Long.class).single();
    }
}
