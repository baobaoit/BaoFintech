package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import io.github.baobaoit.baofintech.ledger.LedgerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
@Transactional
class CardPaymentControllerTest {

    @Autowired
    JdbcClient jdbc;

    MockMvcTester api;
    String payment;

    /** The customer has 100,000 and one card. */
    @BeforeEach
    void createCard(@Autowired WebApplicationContext application, @Autowired LedgerService ledger) {
        api = MockMvcTester.from(application);
        TestAccounts accounts = TestAccounts.create(jdbc, ledger);
        jdbc.sql("INSERT INTO card (token, account_id, last_day) VALUES ('card-1', ?, '2099-12-31')")
                .param(accounts.customer()).update();
        payment = """
                {"terminalId": "terminal-1", "code": "A1", "cardToken": "card-1", "merchantId": %d, "amount": 80000}
                """.formatted(accounts.merchant());
    }

    @Test
    void acceptsAPaymentWithTheHold() {
        MvcTestResult answer = send(payment);

        long hold = jdbc.sql("SELECT id FROM hold").query(Long.class).single();
        assertThat(answer).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"status\": \"ACCEPTED\", \"holdId\": %d}".formatted(hold));
    }

    // The request is valid and got its final answer, so the terminal must not treat it as an error.
    @Test
    void answersARefusalWithOk() {
        assertThat(send(payment.replace("80000", "100001"))).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"status\": \"REFUSED\", \"reason\": \"NOT_ENOUGH_MONEY\"}");
    }

    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', value = {
        "\"amount\": 80000 , \"amount\": -1     , amount must be greater than zero: -1",
        "\"amount\": 80000 , \"amount\": 80000.5, Failed to read request",
        "\"amount\"       , \"none\"          , Failed to read request",
        "\"code\"         , \"none\"          , code is required",
        "card-1           , card-2            , card is unknown",
        "`\"merchantId\": `, `\"merchantId\": -`, does not exist"
    })
    void explainsWhatIsWrongWithARequest(String part, String replacement, String reason) {
        assertThat(send(payment.replace(part, replacement))).hasStatus(HttpStatus.BAD_REQUEST).bodyJson()
                .extractingPath("$.detail").asString().contains(reason);
        assertThat(jdbc.sql("SELECT count(*) FROM hold").query(Long.class).single()).isZero();
    }

    @Test
    void reportsACodeThatWasUsedForAnotherPayment() {
        send(payment);

        assertThat(send(payment.replace("80000", "10000"))).hasStatus(HttpStatus.CONFLICT).bodyJson()
                .extractingPath("$.detail").isEqualTo("code A1 of terminal-1 was already used for a different payment");
    }

    private MvcTestResult send(String json) {
        return api.post().uri("/card-payments").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }
}
