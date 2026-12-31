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
     * Holds money of the customer for the merchant, if the card signed this, is usable and enough is available.
     *
     * <p>Sending the same payment again returns the first answer and holds no more money, even if the
     * card was locked or unlocked in between or the signature is old by now. Payments with the same card
     * wait for each other.
     *
     * @param asked what the terminal asks
     * @param signature what the card signed
     * @return accepted with the hold, or refused with the reason
     * @throws CodeAlreadyUsedException if the terminal used the code for a different payment
     * @throws IllegalArgumentException if the card or merchant is unknown, the signature is wrong or the
     *     amount is too large; nothing is saved then
     */
    CardPaymentResult pay(CardPayment asked, CardSignature signature) {
        // One message for both, so that nobody can find out which tokens exist.
        Card card = cards.lock(asked.token()).filter(found -> found.signed(asked, signature))
                .orElseThrow(() -> new IllegalArgumentException("card is unknown or the signature is wrong"));
        AnsweredPayment answered = cards.findAnswer(asked).orElseGet(() -> answer(asked, signature, card));
        if (!answered.payment().equals(asked)) {
            throw new CodeAlreadyUsedException(asked);
        }
        return answered.result();
    }

    private AnsweredPayment answer(CardPayment asked, CardSignature signature, Card card) {
        AnsweredPayment answered = new AnsweredPayment(asked, decide(asked, signature, card));
        // A repeat waits for the lock of the card, so only a payment with another card finds the code taken.
        if (!cards.save(answered)) {
            throw new CodeAlreadyUsedException(asked);
        }
        return answered;
    }

    private CardPaymentResult decide(CardPayment asked, CardSignature signature, Card card) {
        Instant now = Instant.now();
        if (!card.isUsableAt(now)) {
            return new Refused(Refused.Reason.CARD_NOT_USABLE);
        }
        if (!signature.isRecentAt(now)) {
            return new Refused(Refused.Reason.SIGNATURE_NOT_RECENT);
        }
        return ledger.hold(asked, card.accountId());
    }
}
