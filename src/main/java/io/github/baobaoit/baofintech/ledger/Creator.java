package io.github.baobaoit.baofintech.ledger;

/**
 * Who or what asked for money to move.
 *
 * @param value the name to record, not blank
 */
public record Creator(String value) {

    public Creator {
        RequiredText.check(value, "creator");
    }
}
