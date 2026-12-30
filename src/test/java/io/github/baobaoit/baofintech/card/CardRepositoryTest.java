package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import java.time.LocalDate;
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
        account = jdbc.sql("INSERT INTO account (type) VALUES ('CUSTOMER') RETURNING id").query(Long.class).single();
    }

    @Test
    void findsACardByItsToken() {
        insertCard("card-1", account);

        assertThat(cards.find(new CardToken("card-1")))
                .contains(new Card(new CardToken("card-1"), account, false, LAST_DAY));
        assertThat(cards.find(new CardToken("card-2"))).isEmpty();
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

    private void insertCard(String token, long accountId) {
        jdbc.sql("INSERT INTO card (token, account_id, last_day) VALUES (?, ?, ?)")
                .params(token, accountId, LAST_DAY).update();
    }

    private static void assertRefused(String constraint, Runnable insert) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(insert::run).withMessageContaining(constraint);
    }
}
