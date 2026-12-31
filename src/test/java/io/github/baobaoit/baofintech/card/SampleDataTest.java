package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import java.security.GeneralSecurityException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

/** Fails when a migration breaks the sample data or the examples of the README. */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
@Transactional
@Sql("file:dev/sample-data.sql")
class SampleDataTest {

    @Autowired
    CardService cards;

    @Test
    void givesTheAnswersShownInTheReadme(@Autowired JdbcClient jdbc) throws GeneralSecurityException {
        TestCard card = TestCard.create();
        jdbc.sql("UPDATE card SET public_key = ? WHERE token = 'card-1'").param(card.publicKey()).update();

        assertThat(pay(card, "A1", 80_000)).isEqualTo(new CardPaymentResult.Accepted(1));
        assertThat(pay(card, "A2", 50_000))
                .isEqualTo(new CardPaymentResult.Refused(CardPaymentResult.Refused.Reason.NOT_ENOUGH_MONEY));
    }

    private CardPaymentResult pay(TestCard card, String code, long amount) {
        CardPayment payment = new CardPayment("terminal-1", code, new CardToken("card-1"), 3, amount);
        return cards.pay(payment, card.sign(payment));
    }
}
