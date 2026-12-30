package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.card.CardPaymentResult.Refused;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Decides about card payments. The hold and the saved answer are kept together or not at all. */
@Service
@Transactional
class CardService {

    private final CardRepository cards;
    private final Ledger ledger;

    CardService(CardRepository cards, Ledger ledger) {
        this.cards = cards;
        this.ledger = ledger;
    }

    /**
     * Holds money of the customer for the merchant, if the card is usable and enough is available.
     *
     * <p>Sending the same payment again returns the first answer and holds no more money, even if the
     * card was locked or unlocked in between. Payments with the same card wait for each other.
     *
     * @param asked what the terminal asks
     * @return accepted with the hold, or refused with the reason
     * @throws IllegalArgumentException if the card or merchant is unknown, the amount is too large, or
     *     the code was already used for a different payment; nothing is saved then
     */
    CardPaymentResult pay(CardPayment asked) {
        Card card = cards.lock(asked.token()).orElseThrow(() -> new IllegalArgumentException("card is unknown"));
        AnsweredPayment answered = cards.findAnswer(asked).orElseGet(() -> answer(asked, card));
        if (!answered.payment().equals(asked)) {
            throw alreadyUsed(asked);
        }
        return answered.result();
    }

    private AnsweredPayment answer(CardPayment asked, Card card) {
        AnsweredPayment answered = new AnsweredPayment(asked, card.isUsableAt(Instant.now())
                ? ledger.hold(asked, card.accountId()) : new Refused(Refused.Reason.CARD_NOT_USABLE));
        // A repeat waits for the lock of the card, so only a payment with another card finds the code taken.
        if (!cards.save(answered)) {
            throw alreadyUsed(asked);
        }
        return answered;
    }

    private static IllegalArgumentException alreadyUsed(CardPayment asked) {
        return new IllegalArgumentException("code %s of %s was already used for a different payment"
                .formatted(asked.code(), asked.terminalId()));
    }
}
