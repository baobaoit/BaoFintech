package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import io.github.baobaoit.baofintech.signature.TestSigner;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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

    @Autowired
    JdbcClient jdbc;

    TestSigner terminal = TestSigner.create();

    @Test
    void givesTheAnswersShownInTheReadme() {
        TestCard card = TestCard.create();
        jdbc.sql("UPDATE card SET public_key = ? WHERE token = 'card-1'").param(card.publicKey()).update();
        jdbc.sql("INSERT INTO terminal (id, merchant_id, public_key) VALUES ('terminal-1', 3, ?)")
                .param(terminal.publicKey()).update();

        assertThat(pay(card, "A1", 80_000)).isInstanceOf(CardPaymentResult.Accepted.class);
        assertThat(pay(card, "A2", 50_000))
                .isEqualTo(new CardPaymentResult.Refused(CardPaymentResult.Refused.Reason.NOT_ENOUGH_MONEY));
    }

    @Test
    void savesNewKeysAsOftenAsTheProgramMakesThem(@TempDir Path folder) throws IOException {
        for (int i = 0; i < 2; i++) {
            String instructions = CardTerminalTest.run(folder, "http://localhost", "new-key");
            String sql = instructions.split("\"")[1];
            jdbc.sql(sql).update();

            assertThat(sql).contains(savedKey("card"), savedKey("terminal"), savedKey("merchant"));
        }
    }

    private String savedKey(String table) {
        return jdbc.sql("SELECT public_key FROM " + table).query(String.class).single();
    }

    private CardPaymentResult pay(TestCard card, String code, long amount) {
        CardPayment payment = new CardPayment("terminal-1", code, new CardToken("card-1"), 3, amount);
        CardSignature signature = card.sign(payment);
        String text = payment.textToSign(signature.signedAt());
        return cards.pay(new SignedPayment(payment, signature, terminal.sign(text)));
    }
}
