package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import io.github.baobaoit.baofintech.ledger.LedgerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
@Transactional
class LedgerServiceAdapterTest {

    @Autowired
    Ledger ledger;

    @Test
    void holdsTheMoneyOnceOrSaysThatTooLittleIsAvailable(
            @Autowired JdbcClient jdbc, @Autowired LedgerService ledgerService) {
        TestAccounts accounts = TestAccounts.create(jdbc, ledgerService);
        CardPayment coffee = new CardPayment("terminal-1", "A1", new CardToken("card-1"), accounts.merchant(), 80_000);
        CardPayment cake = new CardPayment("terminal-1", "A2", new CardToken("card-1"), accounts.merchant(), 50_000);

        CardPaymentResult accepted = ledger.hold(coffee, accounts.customer());

        assertThat(ledger.hold(coffee, accounts.customer())).isEqualTo(accepted);
        assertThat(ledger.hold(cake, accounts.customer()))
                .isEqualTo(new CardPaymentResult.Refused(CardPaymentResult.Refused.Reason.NOT_ENOUGH_MONEY));
        assertThat(jdbc.sql("SELECT concat_ws(' ', id, customer_id, merchant_id, amount, created_by) FROM hold")
                .query(String.class).single())
                .isEqualTo("%d %d %d 80000 terminal-1", ((CardPaymentResult.Accepted) accepted).holdId(),
                        accounts.customer(), accounts.merchant());
    }
}
