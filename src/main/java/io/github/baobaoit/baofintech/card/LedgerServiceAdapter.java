package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.ledger.AccountId;
import io.github.baobaoit.baofintech.ledger.Amount;
import io.github.baobaoit.baofintech.ledger.Creator;
import io.github.baobaoit.baofintech.ledger.HoldResult;
import io.github.baobaoit.baofintech.ledger.LedgerService;
import io.github.baobaoit.baofintech.ledger.Reason;
import io.github.baobaoit.baofintech.ledger.RequestInfo;
import io.github.baobaoit.baofintech.ledger.TransactionCode;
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
        HoldResult result = ledger.hold(request, new AccountId(accountId), new AccountId(payment.merchantId()),
                new Amount(payment.amount()));
        return switch (result) {
            case HoldResult.Accepted accepted -> new CardPaymentResult.Accepted(accepted.holdId().value());
            case HoldResult.Refused refused ->
                    new CardPaymentResult.Refused(CardPaymentResult.Refused.Reason.NOT_ENOUGH_MONEY);
        };
    }
}
