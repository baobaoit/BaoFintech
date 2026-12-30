package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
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
    void givesTheAnswersShownInTheReadme() {
        assertThat(pay("A1", "card-1", 80_000)).isEqualTo(new CardPaymentResult.Accepted(1));
        assertThat(pay("A2", "card-1", 50_000))
                .isEqualTo(new CardPaymentResult.Refused(CardPaymentResult.Refused.Reason.NOT_ENOUGH_MONEY));
        assertThat(pay("A3", "card-2", 1_000))
                .isEqualTo(new CardPaymentResult.Refused(CardPaymentResult.Refused.Reason.CARD_NOT_USABLE));
    }

    private CardPaymentResult pay(String code, String token, long amount) {
        return cards.pay(new CardPayment("terminal-1", code, new CardToken(token), 3, amount));
    }
}
