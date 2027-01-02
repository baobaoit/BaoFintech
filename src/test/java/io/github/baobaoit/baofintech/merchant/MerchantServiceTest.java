package io.github.baobaoit.baofintech.merchant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import io.github.baobaoit.baofintech.signature.TestSigner;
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
class MerchantServiceTest {

    @Autowired
    MerchantService merchants;

    @Autowired
    JdbcClient jdbc;

    TestSigner first = TestSigner.create();
    TestSigner second = TestSigner.create();
    long shopA;
    long shopB;

    @BeforeEach
    void openTwoShops() {
        jdbc.sql("TRUNCATE account CASCADE").update();
        shopA = insertMerchant();
        shopB = insertMerchant();
        insertTerminal("terminal-1", shopA, first.publicKey());
        insertTerminal("terminal-2", shopA, second.publicKey());
    }

    @Test
    void acceptsARequestThatTheTerminalSignedForItsOwnMerchant() {
        assertThat(merchants.lockSender(request("terminal-1", shopA, first)))
                .contains(new Terminal("terminal-1", false));
    }

    @Test
    void blocksOneTerminalAndNotTheOthersOfTheShop() {
        jdbc.sql("UPDATE terminal SET blocked = true WHERE id = 'terminal-1'").update();

        assertThat(merchants.lockSender(request("terminal-1", shopA, first)))
                .contains(new Terminal("terminal-1", true));
        assertThat(merchants.lockSender(request("terminal-2", shopA, second)))
                .contains(new Terminal("terminal-2", false));
    }

    @Test
    void refusesEverybodyElse() {
        assertThat(merchants.lockSender(request("terminal-1", shopA, second))).isEmpty();
        assertThat(merchants.lockSender(request("terminal-1", shopB, first))).isEmpty();
        assertThat(merchants.lockSender(request("terminal-3", shopA, first))).isEmpty();
    }

    @Test
    void refusesATextThatChangedAfterSigning() {
        var changed = new TerminalRequest("terminal-1", shopA, "pay 90000", first.sign("pay 80000"));

        assertThat(merchants.lockSender(changed)).isEmpty();
    }

    @Test
    void acceptsACollectionOnlyFromTheMerchant() {
        jdbc.sql("UPDATE merchant SET public_key = ? WHERE account_id = ?").params(second.publicKey(), shopA).update();
        String signature = second.sign("collect");

        assertThat(merchants.isProven(new MerchantRequest(shopA, "collect", signature))).isTrue();
        assertThat(merchants.isProven(new MerchantRequest(shopA, "pay", signature))).isFalse();
        assertThat(merchants.isProven(new MerchantRequest(shopA, "collect", first.sign("collect")))).isFalse();
        assertThat(merchants.isProven(new MerchantRequest(shopB, "collect", signature))).isFalse();
        assertThat(merchants.isProven(new MerchantRequest(-1, "collect", signature))).isFalse();
    }

    @Test
    void refusesTwoTerminalsWithOneName() {
        assertRefused("terminal_pk", () -> insertTerminal("terminal-1", shopB, second.publicKey()));
    }

    @Test
    void refusesATerminalWithoutAMerchant() {
        assertRefused("terminal_merchant_fk", () -> insertTerminal("terminal-3", -1, first.publicKey()));
    }

    private static TerminalRequest request(String terminal, long merchant, TestSigner signer) {
        return new TerminalRequest(terminal, merchant, "pay 80000", signer.sign("pay 80000"));
    }

    private long insertMerchant() {
        long account = jdbc.sql("INSERT INTO account (type) VALUES ('MERCHANT') RETURNING id")
                .query(Long.class).single();
        jdbc.sql("INSERT INTO merchant (account_id) VALUES (?)").param(account).update();
        return account;
    }

    private void insertTerminal(String id, long merchant, String publicKey) {
        jdbc.sql("INSERT INTO terminal (id, merchant_id, public_key) VALUES (?, ?, ?)")
                .params(id, merchant, publicKey).update();
    }

    private static void assertRefused(String constraint, Runnable insert) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(insert::run).withMessageContaining(constraint);
    }
}
