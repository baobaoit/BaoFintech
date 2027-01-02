package io.github.baobaoit.baofintech.merchant;

import io.github.baobaoit.baofintech.signature.SignatureKey;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Knows the merchants and their terminals, and finds out who sent a request. */
@Service
public class MerchantService {

    private final JdbcClient jdbc;

    MerchantService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Finds the terminal that sent a request for its own merchant, and keeps it from being blocked or
     * unblocked until the current database transaction ends. Other requests of the terminal do not wait.
     *
     * <p>The caller does not learn what is wrong, so that it cannot tell others which terminals exist.
     *
     * @param request what was sent
     * @return the terminal, or empty when it is unknown, belongs to another merchant or did not sign this text
     * @throws IllegalStateException if the saved key of the terminal is broken
     */
    public Optional<Terminal> lockSender(TerminalRequest request) {
        return jdbc.sql("SELECT public_key, blocked FROM terminal WHERE id = ? AND merchant_id = ? FOR SHARE")
                .params(request.terminalId(), request.merchantId())
                .query((row, number) -> {
                    SignatureKey key = SignatureKey.parse(row.getString("public_key"));
                    return key.signed(request.text(), request.signature())
                            ? Optional.of(new Terminal(request.terminalId(), row.getBoolean("blocked")))
                            : Optional.<Terminal>empty();
                })
                .optional().flatMap(found -> found);
    }

    /**
     * Checks that a merchant itself sent a request.
     *
     * @param request what was sent
     * @return false when the merchant is unknown, has no key yet or did not sign this text
     * @throws IllegalStateException if the saved key of the merchant is broken
     */
    public boolean isProven(MerchantRequest request) {
        return jdbc.sql("SELECT public_key FROM merchant WHERE account_id = ? AND public_key IS NOT NULL")
                .param(request.merchantId()).query(String.class).optional()
                .filter(key -> SignatureKey.parse(key).signed(request.text(), request.signature()))
                .isPresent();
    }
}
