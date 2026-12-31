package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.awaitility.Awaitility.await;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Not {@code @Transactional} on purpose: the service would join the transaction of the test, and a
 * missing transaction in the service would go unnoticed.
 */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
class LedgerServiceTest {

    private static final AccountId UNKNOWN_ID = new AccountId(-1);

    @Autowired
    LedgerService ledger;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate transaction;

    AccountId cash;
    AccountId customer;
    AccountId merchant;

    @BeforeEach
    void createAccounts() {
        jdbc.sql("TRUNCATE account, ledger_transaction CASCADE").update();
        cash = insertAccount("BANK_CASH");
        customer = insertAccount("CUSTOMER");
        merchant = insertAccount("MERCHANT");
    }

    @Test
    void newAccountHasZeroBalance() {
        assertThat(ledger.balanceOf(customer)).isZero();
    }

    @Test
    void depositThenPaymentChangesEachBalance() {
        deposit("B1", 100_000);
        pay("A1", 30_000);

        assertThat(ledger.balanceOf(cash)).isEqualTo(100_000);
        assertThat(ledger.balanceOf(customer)).isEqualTo(70_000);
        assertThat(ledger.balanceOf(merchant)).isEqualTo(30_000);
    }

    // A shared plan expects few lines, which makes reading a merchant with many lines slow.
    @Test
    void readsEachBalanceWithItsOwnPlan() {
        Long sharedPlans = transaction.execute(status -> {
            // The driver prepares a statement after 5 uses, and PostgreSQL may share its plan after 5 more.
            for (int read = 0; read < 20; read++) {
                ledger.balanceOf(merchant);
            }
            return jdbc.sql("SELECT generic_plans FROM pg_prepared_statements WHERE statement LIKE ?")
                    .param("%FROM ledger_line WHERE account_id%").query(Long.class).single();
        });

        assertThat(sharedPlans).isZero();
    }

    @Test
    void recordsTheReasonAndTheCreator() {
        deposit("B1", 100_000);

        String recorded = jdbc.sql("SELECT reason || ' by ' || created_by FROM ledger_transaction")
                .query(String.class).single();
        assertThat(recorded).isEqualTo("Coffee by teller-1");
    }

    @Test
    void recordsTheTimeTheMoneyMovedNotTheTimeTheRequestStarted() {
        transaction.executeWithoutResult(status -> {
            ledger.balanceOf(customer);
            CompletableFuture.runAsync(() -> deposit("B1", 100_000)).join();
            pay("A1", 80_000);
        });

        List<String> inOrderOfTime = jdbc.sql("SELECT type FROM ledger_transaction ORDER BY created_at")
                .query(String.class).list();
        assertThat(inOrderOfTime).containsExactly("DEPOSIT", "PAYMENT");
    }

    @Test
    void acceptsPaymentOfTheWholeBalance() {
        long deposit = deposit("B1", 100_000);

        TransactionResult result = pay("A1", 100_000);

        assertThat(result).isEqualTo(new TransactionResult.Accepted(deposit + 1));
        assertThat(ledger.balanceOf(customer)).isZero();
    }

    @Test
    void refusesPaymentAboveTheBalanceAndMovesNoMoney() {
        deposit("B1", 100_000);

        TransactionResult result = pay("A1", 120_000);

        assertThat(result).isEqualTo(new TransactionResult.Refused());
        assertThat(countRows()).isEqualTo("transactions=1, lines=2");
    }

    @Test
    void spendsOnlyTheMoneyThatIsNotHeld() {
        deposit("B1", 100_000);
        hold("H1", 80_000);

        assertThat(pay("A1", 50_000)).isEqualTo(new TransactionResult.Refused());
        assertThat(pay("A2", 20_000)).isInstanceOf(TransactionResult.Accepted.class);
        assertThat(ledger.balanceOf(customer)).isEqualTo(80_000);
    }

    @Test
    void holdsOnlyTheMoneyThatIsNotHeldYetAndMovesNone() {
        deposit("B1", 100_000);

        assertThat(hold("H1", 80_000)).isInstanceOf(HoldResult.Accepted.class);
        assertThat(hold("H2", 50_000)).isEqualTo(new HoldResult.Refused());
        assertThat(hold("H3", 20_000)).isInstanceOf(HoldResult.Accepted.class);
        assertThat(ledger.balanceOf(customer)).isEqualTo(100_000);
    }

    @Test
    void freesTheWholeHoldWhenPartOfItIsCollected() {
        deposit("B1", 100_000);
        HoldId hold = heldFor("H1", 80_000);
        hold("H2", 10_000);

        assertThat(collect("C1", hold, 60_000)).isInstanceOf(TransactionResult.Accepted.class);
        assertThat(ledger.balanceOf(merchant)).isEqualTo(60_000);
        assertThat(pay("A1", 30_001)).isEqualTo(new TransactionResult.Refused());
        assertThat(pay("A2", 30_000)).isInstanceOf(TransactionResult.Accepted.class);
    }

    @Test
    void sendingACollectionAgainMovesTheMoneyOnce() {
        deposit("B1", 100_000);
        HoldId hold = heldFor("H1", 80_000);

        TransactionResult first = collect("C1", hold, 60_000);

        assertThat(collect("C1", hold, 60_000)).isEqualTo(first);
        assertThat(ledger.balanceOf(merchant)).isEqualTo(60_000);
    }

    @Test
    void movesNothingWhenTheHoldDoesNotAllowTheCollection() {
        deposit("B1", 100_000);
        HoldId hold = heldFor("H1", 80_000);
        AccountId other = insertAccount("MERCHANT");

        assertThatIllegalArgumentException().isThrownBy(() -> collect("C1", hold, 80_001))
                .withMessage("cannot collect 80001 from a hold of 80000");
        // The same answer as for an unknown hold, so that nobody can find out what others hold.
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ledger.collect(request("merchant-2", "C1"), hold, other, new Amount(80_000)))
                .withMessage("hold does not exist: " + hold.value());
        assertThatIllegalArgumentException().isThrownBy(() -> collect("C1", new HoldId(-1), 80_000))
                .withMessage("hold does not exist: -1");
        assertThat(collect("C1", hold, 80_000)).isInstanceOf(TransactionResult.Accepted.class);
    }

    @Test
    void collectsAHoldOnceWhenAskedTwiceAtTheSameTime() {
        deposit("B1", 100_000);
        HoldId hold = heldFor("H1", 40_000);

        List<CompletableFuture<TransactionResult>> collections =
                startTogether(() -> collect("C1", hold, 40_000), () -> collect("C2", hold, 40_000));
        List<String> outcomes = collections.stream().map(collection -> collection.handle((result, error) ->
                error == null ? "moved" : error.getCause().getMessage()).join()).toList();

        assertThat(outcomes).containsExactlyInAnyOrder("moved", "hold " + hold.value() + " was already collected");
        assertThat(ledger.balanceOf(merchant)).isEqualTo(40_000);
    }

    @Test
    void refusesOneCodeForTwoCollectionsOfTheSameAmount() {
        deposit("B1", 100_000);
        HoldId second = heldFor("H2", 40_000);
        collect("C1", heldFor("H1", 40_000), 40_000);

        assertThatIllegalArgumentException().isThrownBy(() -> collect("C1", second, 40_000))
                .withMessageContaining("already used");
    }

    @Test
    void reversingACollectionGivesTheMoneyBackAndKeepsTheHoldClosed() {
        deposit("B1", 100_000);
        HoldId hold = heldFor("H1", 80_000);
        long collection = ((TransactionResult.Accepted) collect("C1", hold, 80_000)).transactionId();

        assertThat(reverse("R1", collection)).isInstanceOf(TransactionResult.Accepted.class);
        assertThat(pay("A1", 100_000)).isInstanceOf(TransactionResult.Accepted.class);
    }

    @Test
    void holdsMoneyForSevenDays() {
        deposit("B1", 100_000);
        hold("H1", 80_000);

        long days = jdbc.sql("SELECT round(extract(epoch FROM expires_at - created_at) / 86400) FROM hold")
                .query(Long.class).single();
        assertThat(days).isEqualTo(7);
    }

    @Test
    void freesHeldMoneyWhenTheHoldEnds() {
        deposit("B1", 100_000);
        hold("H1", 80_000);
        endHolds();
        hold("H2", 30_000);

        assertThat(pay("A1", 70_001)).isEqualTo(new TransactionResult.Refused());
        assertThat(pay("A2", 70_000)).isInstanceOf(TransactionResult.Accepted.class);
    }

    @Test
    void paysALateMerchantInFullOnlyWhenEnoughIsAvailable() {
        deposit("B1", 100_000);
        HoldId hold = heldFor("H1", 80_000);
        endHolds();
        hold("H2", 50_000);

        assertThat(collect("C1", hold, 80_000)).isEqualTo(new TransactionResult.Refused());
        assertThat(ledger.balanceOf(merchant)).isZero();

        deposit("B2", 30_000);
        assertThat(collect("C1", hold, 80_000)).isEqualTo(new TransactionResult.Refused());
        assertThat(collect("C2", hold, 80_000)).isInstanceOf(TransactionResult.Accepted.class);
        assertThat(ledger.balanceOf(customer)).isEqualTo(50_000);
    }

    @Test
    void acceptsOnlyOneOfAHoldAndAPaymentAtTheSameTime() {
        deposit("B1", 100_000);

        List<CompletableFuture<Object>> requests = startTogether(() -> hold("H1", 80_000), () -> pay("A1", 80_000));
        List<Object> results = requests.stream().map(CompletableFuture::join).toList();

        assertThat(results).filteredOn(result ->
                result instanceof HoldResult.Refused || result instanceof TransactionResult.Refused).hasSize(1);
    }

    @Test
    void sendingAHoldAgainReturnsTheFirstResult() {
        deposit("B1", 100_000);
        HoldResult accepted = hold("H1", 80_000);
        HoldResult refused = hold("H2", 50_000);
        deposit("B2", 100_000);

        assertThat(hold("H1", 80_000)).isEqualTo(accepted);
        assertThat(hold("H2", 50_000)).isEqualTo(refused);
        assertThat(pay("A1", 120_000)).isInstanceOf(TransactionResult.Accepted.class);
    }

    @Test
    void refusesOneCodeForAHoldAndAPayment() {
        deposit("B1", 100_000);
        hold("H1", 30_000);
        pay("A1", 30_000);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> pay("H1", 30_000)).withMessageContaining("already used");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> hold("A1", 30_000)).withMessageContaining("already used");
    }

    @Test
    void ignoresTheHoldsOfAnotherCustomer() {
        AccountId other = insertAccount("CUSTOMER");
        deposit("B1", 100_000);
        deposit("B2", other, 80_000);
        hold("H1", other, 80_000);

        assertThat(pay("A1", 100_000)).isInstanceOf(TransactionResult.Accepted.class);
    }

    @Test
    void acceptsOnlyOneOfTwoPaymentsAtTheSameTime() {
        deposit("B1", 100_000);

        List<CompletableFuture<TransactionResult>> payments =
                startTogether(() -> pay("A1", 80_000), () -> pay("A2", 80_000));
        List<TransactionResult> results = payments.stream().map(CompletableFuture::join).toList();

        assertThat(ledger.balanceOf(customer)).isEqualTo(20_000);
        assertThat(results).containsOnlyOnce(new TransactionResult.Refused());
    }

    @Test
    void refusesAPaymentThatWouldReadAnOldBalance() {
        deposit("B1", 100_000);
        TransactionTemplate repeatableRead = new TransactionTemplate(transaction.getTransactionManager());
        repeatableRead.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);

        assertThatIllegalStateException()
                .isThrownBy(() -> repeatableRead.executeWithoutResult(status -> {
                    // The first read decides which balance this transaction sees until it ends.
                    ledger.balanceOf(customer);
                    CompletableFuture.runAsync(() -> pay("A1", 80_000)).join();
                    pay("A2", 80_000);
                }))
                .withMessage("moving money needs READ COMMITTED, not repeatable read");
        assertThat(ledger.balanceOf(customer)).isEqualTo(20_000);
    }

    @Test
    void sendingAPaymentAgainMovesTheMoneyOnce() {
        deposit("B1", 100_000);

        TransactionResult first = pay("A1", 30_000);

        assertThat(pay("A1", 30_000)).isEqualTo(first);
        assertThat(ledger.balanceOf(customer)).isEqualTo(70_000);
    }

    @Test
    void refusedPaymentStaysRefusedAfterADeposit() {
        deposit("B1", 100_000);
        pay("A1", 120_000);
        deposit("B2", 50_000);

        assertThat(pay("A1", 120_000)).isEqualTo(new TransactionResult.Refused());
        assertThat(ledger.balanceOf(customer)).isEqualTo(150_000);
    }

    @Test
    void refusesACodeThatWasUsedForAnotherPayment() {
        deposit("B1", 100_000);
        pay("A1", 30_000);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> pay("A1", 50_000))
                .withMessage("code A1 of terminal-1 was already used for a different request");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ledger.payment(
                        request("terminal-1", "A1"), customer, insertAccount("MERCHANT"), new Amount(30_000)))
                .withMessageContaining("already used");
        assertThat(ledger.balanceOf(customer)).isEqualTo(70_000);
    }

    @Test
    void samePaymentSentTwiceAtTheSameTimeGetsOneResult() {
        deposit("B1", 100_000);

        List<CompletableFuture<TransactionResult>> payments =
                startTogether(() -> pay("A1", 30_000), () -> pay("A1", 30_000));

        assertThat(payments.get(0).join()).isEqualTo(payments.get(1).join());
        assertThat(ledger.balanceOf(customer)).isEqualTo(70_000);
    }

    @Test
    void refusesACodeThatAnotherCustomerUsesAtTheSameTime() {
        AccountId other = insertAccount("CUSTOMER");
        deposit("B1", 100_000);
        deposit("B2", other, 100_000);

        List<CompletableFuture<TransactionResult>> payments =
                startTogether(() -> pay("A1", 30_000), () -> pay("A1", other, 30_000));
        List<String> outcomes = payments.stream().map(payment -> payment.handle((result, error) ->
                error == null ? "moved" : error.getCause().getMessage()).join()).toList();

        assertThat(outcomes).containsExactlyInAnyOrder(
                "moved", "code A1 of terminal-1 was already used for a different request");
        assertThat(ledger.balanceOf(merchant)).isEqualTo(30_000);
        assertThat(countRows()).isEqualTo("transactions=3, lines=6");
    }

    @Test
    void sendingADepositAgainMovesTheMoneyOnce() {
        long first = deposit("B1", 100_000);

        assertThat(deposit("B1", 100_000)).isEqualTo(first);
        assertThat(ledger.balanceOf(customer)).isEqualTo(100_000);
    }

    @Test
    void sameDepositSentTwiceAtTheSameTimeGetsOneResult() {
        List<CompletableFuture<Long>> deposits =
                startTogether(() -> deposit("B1", 100_000), () -> deposit("B1", 100_000));

        assertThat(deposits.get(0).join()).isEqualTo(deposits.get(1).join());
        assertThat(ledger.balanceOf(customer)).isEqualTo(100_000);
    }

    @Test
    void refusesACodeThatWasUsedForAnotherDeposit() {
        deposit("B1", 100_000);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> deposit("B1", 50_000))
                .withMessage("code B1 of teller-1 was already used for a different request");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> deposit("B1", insertAccount("CUSTOMER"), 100_000))
                .withMessageContaining("already used");
        assertThat(countRows()).isEqualTo("transactions=1, lines=2");
    }

    @Test
    void depositDoesNotWaitForAPaymentOfTheSameCustomer() {
        deposit("B1", 100_000);

        transaction.executeWithoutResult(status -> {
            pay("A1", 30_000);
            var deposit = CompletableFuture.supplyAsync(() -> deposit("B2", 50_000));

            assertThat(deposit).succeedsWithin(Duration.ofSeconds(5));
        });

        assertThat(ledger.balanceOf(customer)).isEqualTo(120_000);
    }

    @Test
    void refusesUnknownAccountAndWritesNothing() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> deposit("B1", UNKNOWN_ID, 100_000))
                .withMessage("account does not exist: -1");

        assertThat(countRows()).isEqualTo("transactions=0, lines=0");
    }

    @Test
    void leavesNothingWhenTheCreditLineFailsSoTheCodeStillWorks() {
        jdbc.sql("ALTER TABLE ledger_line ADD CONSTRAINT test_no_credit CHECK (side <> 'CREDIT')").update();
        try {
            assertThatExceptionOfType(DataIntegrityViolationException.class)
                    .isThrownBy(() -> deposit("B1", 100_000))
                    .withMessageContaining("test_no_credit");
            assertThat(countRows()).isEqualTo("transactions=0, lines=0");
        } finally {
            jdbc.sql("ALTER TABLE ledger_line DROP CONSTRAINT test_no_credit").update();
        }

        deposit("B1", 100_000);
        assertThat(ledger.balanceOf(customer)).isEqualTo(100_000);
    }

    @Test
    void keepsTheHoldOpenWhenACollectionFailsHalfway() {
        deposit("B1", 100_000);
        HoldId hold = heldFor("H1", 80_000);
        jdbc.sql("ALTER TABLE ledger_line ADD CONSTRAINT test_no_merchant CHECK (account_id <> %d)"
                .formatted(merchant.value())).update();
        try {
            assertThatExceptionOfType(DataIntegrityViolationException.class)
                    .isThrownBy(() -> collect("C1", hold, 60_000)).withMessageContaining("test_no_merchant");
        } finally {
            jdbc.sql("ALTER TABLE ledger_line DROP CONSTRAINT test_no_merchant").update();
        }

        assertThat(ledger.balanceOf(customer)).isEqualTo(100_000);
        assertThat(pay("A1", 20_001)).isEqualTo(new TransactionResult.Refused());
        assertThat(collect("C1", hold, 60_000)).isInstanceOf(TransactionResult.Accepted.class);
    }

    @Test
    void reversalGivesTheMoneyBackOnce() {
        deposit("B1", 500_000);
        long wrongPayment = ((TransactionResult.Accepted) pay("A1", 500_000)).transactionId();

        TransactionResult first = reverse("R1", wrongPayment);

        assertThat(first).isEqualTo(new TransactionResult.Accepted(wrongPayment + 1));
        assertThat(reverse("R1", wrongPayment)).isEqualTo(first);
        assertThat(ledger.balanceOf(customer)).isEqualTo(500_000);
        assertThat(ledger.balanceOf(merchant)).isZero();
    }

    @Test
    void refusesAReversalWhenTheMoneyIsAlreadySpent() {
        long deposit = deposit("B1", 100_000);
        pay("A1", 30_000);

        assertThat(reverse("R1", deposit)).isEqualTo(new TransactionResult.Refused());
        assertThat(ledger.balanceOf(customer)).isEqualTo(70_000);
    }

    @Test
    void refusesAReversalOfHeldMoney() {
        long deposit = deposit("B1", 100_000);
        hold("H1", 80_000);

        assertThat(reverse("R1", deposit)).isEqualTo(new TransactionResult.Refused());
    }

    @Test
    void refusesToReverseTheSameTransactionTwice() {
        long deposit = deposit("B1", 100_000);
        reverse("R1", deposit);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> reverse("R2", deposit))
                .withMessage("transaction " + deposit + " was already reversed");
    }

    @Test
    void refusesToReverseASavedReversal() {
        long reversal = ((TransactionResult.Accepted) reverse("R1", deposit("B1", 100_000))).transactionId();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> reverse("R2", reversal))
                .withMessage("a reversal cannot be reversed: " + reversal);
    }

    @Test
    void refusesOneCodeForTwoReversalsOfTheSameAmount() {
        long first = deposit("B1", 100_000);
        long second = deposit("B2", 100_000);
        reverse("R1", first);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> reverse("R1", second))
                .withMessageContaining("already used");
        assertThat(ledger.balanceOf(customer)).isEqualTo(100_000);
    }

    @Test
    void refusesToReverseAnUnknownTransaction() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> reverse("R1", -1))
                .withMessage("transaction does not exist: -1");
    }

    @Test
    void twoPeopleReversingAtTheSameTimeMoveTheMoneyOnce() {
        long deposit = deposit("B1", 100_000);
        deposit("B2", 100_000);

        List<CompletableFuture<TransactionResult>> reversals =
                startTogether(() -> reverse("R1", deposit), () -> reverse("R2", deposit));
        List<String> outcomes = reversals.stream().map(reversal -> reversal.handle((result, error) ->
                error == null ? "moved" : error.getCause().getMessage()).join()).toList();

        assertThat(outcomes).containsExactlyInAnyOrder("moved", "transaction " + deposit + " was already reversed");
        assertThat(ledger.balanceOf(customer)).isEqualTo(100_000);
    }

    private AccountId insertAccount(String type) {
        return new AccountId(jdbc.sql("INSERT INTO account (type) VALUES (?) RETURNING id")
                .param(type).query(Long.class).single());
    }

    private HoldResult hold(String code, long amount) {
        return hold(code, customer, amount);
    }

    private HoldResult hold(String code, AccountId payer, long amount) {
        return ledger.hold(request("terminal-1", code), payer, merchant, new Amount(amount));
    }

    private void endHolds() {
        jdbc.sql("UPDATE hold SET created_at = created_at - interval '7 days', expires_at = clock_timestamp()").update();
    }

    private HoldId heldFor(String code, long amount) {
        return ((HoldResult.Accepted) hold(code, amount)).holdId();
    }

    private TransactionResult collect(String code, HoldId hold, long amount) {
        return ledger.collect(request("merchant-1", code), hold, merchant, new Amount(amount));
    }

    private long deposit(String code, long amount) {
        return deposit(code, customer, amount);
    }

    private long deposit(String code, AccountId receiver, long amount) {
        return ledger.deposit(request("teller-1", code), cash, receiver, new Amount(amount));
    }

    private TransactionResult pay(String code, long amount) {
        return pay(code, customer, amount);
    }

    private TransactionResult pay(String code, AccountId payer, long amount) {
        return ledger.payment(request("terminal-1", code), payer, merchant, new Amount(amount));
    }

    private TransactionResult reverse(String code, long transactionId) {
        return ledger.reverse(request("office", code), transactionId);
    }

    private static RequestInfo request(String sender, String code) {
        return new RequestInfo(new TransactionCode(sender, code), new Reason("Coffee"), new Creator(sender));
    }

    // Blocks writing but not reading, so both requests are under way before either can finish.
    private <T> List<CompletableFuture<T>> startTogether(Supplier<T> first, Supplier<T> second) {
        return transaction.execute(status -> {
            jdbc.sql("LOCK TABLE ledger_transaction, hold IN SHARE MODE").update();
            var started = List.of(CompletableFuture.supplyAsync(first), CompletableFuture.supplyAsync(second));
            await().until(() -> countWaitingForLocks() == 2);
            return started;
        });
    }

    private long countWaitingForLocks() {
        return jdbc.sql("SELECT count(*) FROM pg_locks WHERE NOT granted").query(Long.class).single();
    }

    private String countRows() {
        return jdbc.sql("""
                        SELECT format('transactions=%s, lines=%s',
                                      (SELECT count(*) FROM ledger_transaction), (SELECT count(*) FROM ledger_line))
                        """).query(String.class).single();
    }
}
