package io.github.baobaoit.baofintech.ledger;

/**
 * Why money moves.
 *
 * @param value the text to record, not blank
 */
public record Reason(String value) {

    public Reason {
        RequiredText.check(value, "reason");
    }
}
