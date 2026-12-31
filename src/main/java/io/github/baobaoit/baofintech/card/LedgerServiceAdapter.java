package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.ledger.AccountId;
import io.github.baobaoit.baofintech.ledger.Amount;
import io.github.baobaoit.baofintech.ledger.Creator;
import io.github.baobaoit.baofintech.ledger.HoldId;
import io.github.baobaoit.baofintech.ledger.HoldResult;
import io.github.baobaoit.baofintech.ledger.LedgerService;
import io.github.baobaoit.baofintech.ledger.Reason;
import io.github.baobaoit.baofintech.ledger.RequestInfo;
import io.github.baobaoit.baofintech.ledger.TransactionCode;
import io.github.baobaoit.baofintech.ledger.TransactionResult;
import org.springframework.stereotype.Component;

@Component
class LedgerServiceAdapter implements Ledger {

    private final LedgerService ledger;

    LedgerServiceAdapter(LedgerService ledger) {
        this.ledger = ledger;
    }

    @Override
    public CardPaymentResult hold(CardPayment payment, long accountId) {
        RequestInfo request = new RequestInfo(new TransactionCode(payment.terminalId(), payment.code()),
                new Reason("Card payment"), new Creator(payment.terminalId()));
        try {
            return switch (ledger.hold(request, new AccountId(accountId), new AccountId(payment.merchantId()),
                    new Amount(payment.amount()))) {
                case HoldResult.Accepted accepted -> new CardPaymentResult.Accepted(accepted.holdId().value());
                case HoldResult.Refused refused ->
                        new CardPaymentResult.Refused(CardPaymentResult.Refused.Reason.NOT_ENOUGH_MONEY);
            };
        } catch (io.github.baobaoit.baofintech.ledger.CodeAlreadyUsedException used) {
            throw new CodeAlreadyUsedException(payment);
        }
    }

    @Override
    public CardCollectionResult collect(CardCollection collection) {
        // No terminal can have a colon in its id, so a merchant never shares its codes with one.
        String sender = "merchant:" + collection.merchantId();
        RequestInfo request = new RequestInfo(new TransactionCode(sender, collection.code()),
                new Reason("Card payment"), new Creator(sender));
        try {
            return switch (ledger.collect(request, new HoldId(collection.holdId()),
                    new AccountId(collection.merchantId()), new Amount(collection.amount()))) {
                case TransactionResult.Accepted accepted ->
                        new CardCollectionResult.Accepted(accepted.transactionId());
                case TransactionResult.Refused refused -> new CardCollectionResult.Refused();
            };
        } catch (io.github.baobaoit.baofintech.ledger.CodeAlreadyUsedException used) {
            throw new CodeAlreadyUsedException(collection);
        }
    }
}
