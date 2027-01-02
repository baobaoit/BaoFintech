package io.github.baobaoit.baofintech.merchant;

import io.github.baobaoit.baofintech.signature.SignatureKey;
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
     * Checks that the terminal itself sent a request, for its own merchant.
     *
     * <p>The caller does not learn what is wrong, so that it cannot tell others which terminals exist.
     *
     * @param request what was sent
     * @return false when the terminal is unknown, belongs to another merchant or did not sign this text
     * @throws IllegalStateException if the saved key of the terminal is broken
     */
    public boolean isProven(TerminalRequest request) {
        return jdbc.sql("SELECT public_key FROM terminal WHERE id = ? AND merchant_id = ?")
                .params(request.terminalId(), request.merchantId()).query(String.class).optional()
                .filter(key -> SignatureKey.parse(key).signed(request.text(), request.signature()))
                .isPresent();
    }
}
