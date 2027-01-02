package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import io.github.baobaoit.baofintech.ledger.LedgerService;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
    TestAccounts accounts;
    TestCard card;

    /** The customer has 100,000 and one card. */
    @BeforeEach
    void createCard(@Autowired WebApplicationContext application, @Autowired LedgerService ledger) {
        api = MockMvcTester.from(application);
        accounts = TestAccounts.create(jdbc, ledger);
        card = TestCard.create();
        jdbc.sql("INSERT INTO card (token, account_id, last_day, public_key) VALUES ('card-1', ?, '2099-12-31', ?)")
                .params(accounts.customer(), card.publicKey()).update();
    }

    @Test
    void acceptsAPaymentWithTheHold() {
        MvcTestResult answer = send(signed(accounts.merchant(), 80_000));

        long hold = jdbc.sql("SELECT id FROM hold").query(Long.class).single();
        assertThat(answer).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"status\": \"ACCEPTED\", \"holdId\": %d}".formatted(hold));
    }

    // The request is valid and got its final answer, so the terminal must not treat it as an error.
    @Test
    void answersARefusalWithOk() {
        assertThat(send(signed(accounts.merchant(), 100_001))).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"status\": \"REFUSED\", \"reason\": \"NOT_ENOUGH_MONEY\"}");
    }

    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', value = {
        "\"amount\": 80000 , \"amount\": -1     , amount must be greater than zero: -1",
        "\"amount\": 80000 , \"amount\": 80000.5, Failed to read request",
        "\"amount\"       , \"none\"          , Failed to read request",
        "\"code\"         , \"none\"          , code is required",
        "\"signature\"    , \"none\"          , signature is required",
        "\"signedAt\"     , \"none\"          , Failed to read request",
        "\"terminalSignature\", \"none\"     , terminal signature is required",
        "\"signature\": \" , \"signature\": \"AAAA, card is unknown or the signature is wrong"
    })
    void explainsWhatIsWrongWithARequest(String part, String replacement, String reason) {
        String request = signed(accounts.merchant(), 80_000).replace(part, replacement);

        assertThat(send(request)).hasStatus(HttpStatus.BAD_REQUEST).bodyJson()
                .extractingPath("$.detail").asString().contains(reason);
        assertThat(jdbc.sql("SELECT count(*) FROM hold").query(Long.class).single()).isZero();
    }

    // One message for all, so that nobody can find out which terminals exist.
    @ParameterizedTest
    @CsvSource({
        "'\"terminalId\": \"terminal-1', '\"terminalId\": \"terminal-2'",
        "'\"merchantId\": '           , '\"merchantId\": 9'",
        "'\"amount\": 80000'          , '\"amount\": 80001'",
        "'\"terminalSignature\": \"'   , '\"terminalSignature\": \"AAAA'"
    })
    void acceptsPaymentsOnlyFromTheTerminal(String part, String replacement) {
        String request = signed(accounts.merchant(), 80_000).replace(part, replacement);

        assertThat(send(request)).hasStatus(HttpStatus.UNAUTHORIZED).hasHeader("WWW-Authenticate", "TerminalSignature")
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("terminal is unknown, of another merchant, or did not sign this");
    }

    @Test
    void reportsACodeThatWasUsedForAnotherPayment() {
        send(signed(accounts.merchant(), 80_000));

        assertThat(send(signed(accounts.merchant(), 10_000))).hasStatus(HttpStatus.CONFLICT).bodyJson()
                .extractingPath("$.detail").isEqualTo("code A1 of terminal-1 was already used for a different payment");
    }

    @Test
    void collectsAHoldOnceEvenWhenTheCardAndTheTerminalWereStoppedAfterThePayment() {
        String request = collection(holdMoney(), 60_000);
        jdbc.sql("UPDATE card SET locked = true").update();
        jdbc.sql("UPDATE terminal SET blocked = true").update();

        MvcTestResult first = send("/card-collections", request);
        MvcTestResult again = send("/card-collections", request);

        long id = jdbc.sql("SELECT id FROM ledger_transaction WHERE type = 'COLLECTION'").query(Long.class).single();
        assertThat(first).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"status\": \"ACCEPTED\", \"transactionId\": %d}".formatted(id));
        assertThat(again).hasStatusOk().bodyJson().isStrictlyEqualTo("{\"status\": \"ACCEPTED\", \"transactionId\": %d}"
                .formatted(id));
    }

    @ParameterizedTest
    @CsvSource({
        "\"signature\"   , \"none\"          , signature is required",
        "\"holdId\"      , \"none\"          , Failed to read request",
        "\"code\"        , \"none\"          , code is required"
    })
    void explainsWhatIsWrongWithACollection(String part, String replacement, String reason) {
        String request = collection(holdMoney(), 60_000).replace(part, replacement);

        assertThat(send("/card-collections", request)).hasStatus(HttpStatus.BAD_REQUEST).bodyJson()
                .extractingPath("$.detail").asString().contains(reason);
    }

    @ParameterizedTest
    @CsvSource({
        "0, 80001, cannot collect 80001 from a hold of 80000",
        "0, 0    , amount must be greater than zero",
        "1, 60000, hold does not exist"
    })
    void explainsWhyAHoldCannotBeCollected(long otherHold, long amount, String reason) {
        String request = collection(holdMoney() + otherHold, amount);

        assertThat(send("/card-collections", request)).hasStatus(HttpStatus.BAD_REQUEST).bodyJson()
                .extractingPath("$.detail").asString().contains(reason);
    }

    // Otherwise whoever knows the hold could collect 1 VND and close it.
    @Test
    void keepsTheHoldOpenUnlessTheMerchantCollects() {
        long hold = holdMoney();
        CardCollection stolen = new CardCollection(accounts.merchant(), "C1", hold, 1);
        String byTheTerminal = json(stolen, accounts.terminal().sign(stolen.textToSign()));
        String changed = collection(hold, 60_000).replace("60000", "1");

        for (String request : List.of(byTheTerminal, changed)) {
            assertThat(send("/card-collections", request)).hasStatus(HttpStatus.UNAUTHORIZED)
                    .hasHeader("WWW-Authenticate", "MerchantSignature").bodyJson()
                    .extractingPath("$.detail").isEqualTo("merchant is unknown or did not sign this");
        }
        assertThat(send("/card-collections", collection(hold, 80_000))).hasStatusOk();
    }

    // Somebody may have copied the request with the wrong number. It must not close a hold that is made later.
    @Test
    void neverCollectsAHoldThatWasMadeAfterTheRequest() {
        String wrongNumber = collection(holdMoney() + 1, 1);
        assertThat(send("/card-collections", wrongNumber)).hasStatus(HttpStatus.BAD_REQUEST);

        send(signed("A2", accounts.merchant(), 20_000));

        assertThat(jdbc.sql("SELECT count(*) FROM hold").query(Long.class).single()).isEqualTo(2);
        assertThat(send("/card-collections", wrongNumber)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    // Final like a refused payment, so the merchant must not treat it as an error and send it again.
    @Test
    void answersALateCollectionWithARefusalWhenTheMoneyIsGone() {
        String late = collection(holdMoney(), 80_000);
        jdbc.sql("UPDATE hold SET created_at = now() - interval '7 days', expires_at = now()").update();
        send(signed("A2", accounts.merchant(), 50_000));

        assertThat(send("/card-collections", late)).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"status\": \"REFUSED\", \"reason\": \"NOT_ENOUGH_MONEY\"}");
    }

    @Test
    void reportsACodeThatWasUsedForAnotherCollection() {
        long hold = holdMoney();
        send("/card-collections", collection(hold, 60_000));

        assertThat(send("/card-collections", collection(hold, 50_000))).hasStatus(HttpStatus.CONFLICT).bodyJson()
                .extractingPath("$.detail").asString().endsWith("was already used for a different collection");
    }

    // A 500 would tell the sender to send the same request again.
    @ParameterizedTest
    @ValueSource(strings = {"zero in token", "long payment code", "zero in collection code", "long collection code"})
    void refusesTextThatTheDatabaseCannotStore(String problem) {
        // Random, because PostgreSQL compresses repeated letters until they fit.
        String tooLong = new Random(1).ints(8_000, 'a', 'z' + 1)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
        String collection = collection(holdMoney(), 60_000);

        MvcTestResult answer = switch (problem) {
            case "zero in token" -> send(signed(accounts.merchant(), 10_000).replace("card-1", "card\\u0000"));
            case "long payment code" -> send(signed(accounts.merchant(), 10_000)
                    .replace("\"code\": \"A1", "\"code\": \"" + tooLong));
            case "zero in collection code" -> send("/card-collections", collection.replace("C1", "C\\u0000"));
            default -> send("/card-collections", collection.replace("C1", tooLong));
        };

        assertThat(answer).hasStatus(HttpStatus.BAD_REQUEST).bodyJson()
                .extractingPath("$.detail").asString().contains("at most 64 letters, digits and dashes");
    }

    private long holdMoney() {
        send(signed(accounts.merchant(), 80_000));
        return jdbc.sql("SELECT id FROM hold").query(Long.class).single();
    }

    private String collection(long hold, long amount) {
        CardCollection collection = new CardCollection(accounts.merchant(), "C1", hold, amount);
        return json(collection, accounts.merchantKey().sign(collection.textToSign()));
    }

    private static String json(CardCollection asked, String signature) {
        return "{\"merchantId\": %d, \"code\": \"%s\", \"holdId\": %d, \"amount\": %d, \"signature\": \"%s\"}"
                .formatted(asked.merchantId(), asked.code(), asked.holdId(), asked.amount(), signature);
    }

    private String signed(long merchant, long amount) {
        return signed("A1", merchant, amount);
    }

    private String signed(String code, long merchant, long amount) {
        CardPayment payment = new CardPayment("terminal-1", code, new CardToken("card-1"), merchant, amount);
        SignedPayment signed = accounts.sign(payment, card.sign(payment));
        return """
                {"terminalId": "terminal-1", "code": "%s", "cardToken": "card-1", "merchantId": %d, "amount": %d,
                 "signedAt": %d, "signature": "%s", "terminalSignature": "%s"}
                """.formatted(code, merchant, amount, signed.cardSignature().signedAt(), signed.cardSignature().value(),
                signed.terminalSignature());
    }

    private MvcTestResult send(String json) {
        return send("/card-payments", json);
    }

    private MvcTestResult send(String path, String json) {
        return api.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }
}
