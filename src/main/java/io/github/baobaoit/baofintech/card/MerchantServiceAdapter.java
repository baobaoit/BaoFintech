package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.merchant.MerchantService;
import io.github.baobaoit.baofintech.merchant.TerminalRequest;
import org.springframework.stereotype.Component;

@Component
class MerchantServiceAdapter implements Terminals {

    private final MerchantService merchants;

    MerchantServiceAdapter(MerchantService merchants) {
        this.merchants = merchants;
    }

    @Override
    public boolean sent(SignedPayment asked) {
        CardPayment payment = asked.payment();
        return merchants.isProven(new TerminalRequest(
                payment.terminalId(), payment.merchantId(), asked.text(), asked.terminalSignature()));
    }
}
