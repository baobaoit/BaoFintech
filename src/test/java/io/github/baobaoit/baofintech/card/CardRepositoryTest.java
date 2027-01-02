package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import io.github.baobaoit.baofintech.card.CardPaymentResult.Refused;
import io.github.baobaoit.baofintech.signature.SignatureKey;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.time.LocalDate;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
@Transactional
class CardRepositoryTest {

    private static final LocalDate LAST_DAY = LocalDate.parse("2030-12-31");

    @Autowired
    CardRepository cards;

    @Autowired
    JdbcClient jdbc;

    long account;

    @BeforeEach
    void createAccount() {
        jdbc.sql("TRUNCATE account CASCADE").update();
        account = jdbc.sql("INSERT INTO account (type) VALUES ('CUSTOMER') RETURNING id").query(Long.class).single();
    }

    @Test
    void findsACardByItsToken() throws NoSuchAlgorithmException {
        insertCard("card-1", account);

        assertThat(cards.lock(new CardToken("card-1")))
                .contains(new Card(new CardToken("card-1"), account, false, LAST_DAY, null));

        PublicKey key = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().getPublic();
        jdbc.sql("UPDATE card SET public_key = ?").param(Base64.getEncoder().encodeToString(key.getEncoded())).update();
        assertThat(cards.lock(new CardToken("card-1"))).get().extracting(Card::key).isEqualTo(new SignatureKey(key));
        assertThat(cards.lock(new CardToken("card-2"))).isEmpty();
    }

    @Test
    void findsTheFirstAnswerByItsTerminalAndCode() {
        insertCard("card-1", account);
        AnsweredPayment accepted = answer("terminal-1", "A1", new CardPaymentResult.Accepted(insertHold()));
        AnsweredPayment refused = answer("terminal-2", "A1", new Refused(Refused.Reason.CARD_NOT_USABLE));
        AnsweredPayment later = answer("terminal-1", "A1", new Refused(Refused.Reason.NOT_ENOUGH_MONEY));
        AnsweredPayment unanswered = answer("terminal-1", "A2", null);

        assertThat(cards.save(accepted)).isTrue();
        assertThat(cards.save(refused)).isTrue();
        assertThat(cards.save(later)).isFalse();

        assertThat(cards.findAnswer(accepted.payment())).contains(accepted);
        assertThat(cards.findAnswer(refused.payment())).contains(refused);
        assertThat(cards.findAnswer(unanswered.payment())).isEmpty();
        assertRefused("card_payment_one_answer", () -> cards.save(unanswered));
    }

    @Test
    void refusesTwoCardsWithOneToken() {
        insertCard("card-1", account);

        assertRefused("card_pk", () -> insertCard("card-1", account));
    }

    @Test
    void refusesACardWithoutAnAccount() {
        assertRefused("card_account_fk", () -> insertCard("card-1", -1));
    }

    @Test
    void refusesToStoreACardNumber() {
        assertRefused("card_token_is_no_card_number", () -> insertCard("0000000000000000", account));
    }

    private static AnsweredPayment answer(String terminal, String code, CardPaymentResult result) {
        return new AnsweredPayment(new CardPayment(terminal, code, new CardToken("card-1"), 7, 80_000), result);
    }

    private long insertHold() {
        return jdbc.sql("""
                INSERT INTO hold (customer_id, merchant_id, amount, reason, created_by, expires_at)
                VALUES (?, ?, 80000, 'Card payment', 'terminal-1', now() + interval '7 days') RETURNING id
                """).params(account, account).query(Long.class).single();
    }

    private void insertCard(String token, long accountId) {
        jdbc.sql("INSERT INTO card (token, account_id, last_day) VALUES (?, ?, ?)")
                .params(token, accountId, LAST_DAY).update();
    }

    private static void assertRefused(String constraint, Runnable insert) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(insert::run).withMessageContaining(constraint);
    }
}
