package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.card.CardPaymentResult.Accepted;
import io.github.baobaoit.baofintech.card.CardPaymentResult.Refused;
import io.github.baobaoit.baofintech.signature.SignatureKey;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCardRepository implements CardRepository {

    private final JdbcClient jdbc;

    JdbcCardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Card> lock(CardToken token) {
        return jdbc.sql("SELECT account_id, locked, last_day, public_key FROM card WHERE token = ? FOR NO KEY UPDATE")
                .param(token.value())
                .query((row, number) -> new Card(token, row.getLong("account_id"), row.getBoolean("locked"),
                        row.getObject("last_day", LocalDate.class),
                        Optional.ofNullable(row.getString("public_key")).map(SignatureKey::parse).orElse(null)))
                .optional();
    }

    @Override
    public Optional<AnsweredPayment> findAnswer(CardPayment payment) {
        return jdbc.sql("""
                        SELECT card_token, merchant_id, amount, hold_id, refusal
                        FROM card_payment WHERE terminal_id = ? AND code = ?
                        """)
                .params(payment.terminalId(), payment.code())
                .query((row, number) -> {
                    CardPayment first = new CardPayment(payment.terminalId(), payment.code(),
                            new CardToken(row.getString("card_token")),
                            row.getLong("merchant_id"), row.getLong("amount"));
                    String refusal = row.getString("refusal");
                    return new AnsweredPayment(first, refusal == null ? new Accepted(row.getLong("hold_id"))
                            : new Refused(Refused.Reason.valueOf(refusal)));
                })
                .optional();
    }

    @Override
    public boolean save(AnsweredPayment answered) {
        CardPayment payment = answered.payment();
        return jdbc.sql("""
                        INSERT INTO card_payment (terminal_id, code, card_token, merchant_id, amount, hold_id, refusal)
                        VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (terminal_id, code) DO NOTHING
                        """)
                .params(payment.terminalId(), payment.code(), payment.token().value(), payment.merchantId(),
                        payment.amount(), answered.result() instanceof Accepted accepted ? accepted.holdId() : null,
                        answered.result() instanceof Refused refused ? refused.reason().name() : null)
                .update() == 1;
    }
}
