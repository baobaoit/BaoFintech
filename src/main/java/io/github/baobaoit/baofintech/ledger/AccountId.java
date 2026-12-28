package io.github.baobaoit.baofintech.ledger;

/**
 * Names one account, so that no other number can take its place.
 *
 * @param value the id given by storage
 */
public record AccountId(long value) {
}
