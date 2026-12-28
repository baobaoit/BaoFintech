package io.github.baobaoit.baofintech.ledger;

/**
 * Names one request, so that sending it again does not move the money again. The sender creates it
 * before the first attempt and uses it for every retry.
 *
 * @param senderId the terminal, bank counter or back office that asks, not blank
 * @param value the code, unique for this sender, not blank
 */
public record TransactionCode(String senderId, String value) {

    public TransactionCode {
        LedgerTransaction.requireText(senderId, "senderId");
        LedgerTransaction.requireText(value, "value");
    }
}
