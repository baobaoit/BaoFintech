package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class RequestInfoTest {

    @Test
    void refusesAMissingPart() {
        TransactionCode code = new TransactionCode("terminal-1", "A1");
        Reason reason = new Reason("Coffee");
        Creator creator = new Creator("terminal-1");

        assertThatIllegalArgumentException().isThrownBy(() -> new RequestInfo(null, reason, creator));
        assertThatIllegalArgumentException().isThrownBy(() -> new RequestInfo(code, null, creator));
        assertThatIllegalArgumentException().isThrownBy(() -> new RequestInfo(code, reason, null))
                .withMessage("code, reason and creator are required");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void refusesABlankReasonOrCreator(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Reason(blank)).withMessage("reason is required");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Creator(blank)).withMessage("creator is required");
    }
}
