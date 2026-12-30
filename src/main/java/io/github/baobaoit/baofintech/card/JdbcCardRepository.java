package io.github.baobaoit.baofintech.card;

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
    public Optional<Card> find(CardToken token) {
        return jdbc.sql("SELECT account_id, locked, last_day FROM card WHERE token = ?").param(token.value())
                .query((row, number) -> new Card(token, row.getLong("account_id"), row.getBoolean("locked"),
                        row.getObject("last_day", LocalDate.class)))
                .optional();
    }
}
