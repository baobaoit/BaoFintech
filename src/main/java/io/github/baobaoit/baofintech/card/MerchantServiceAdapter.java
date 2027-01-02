package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.merchant.MerchantRequest;
import io.github.baobaoit.baofintech.merchant.MerchantService;
import io.github.baobaoit.baofintech.merchant.TerminalRequest;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class MerchantServiceAdapter implements Terminals, Merchants {

    private final MerchantService merchants;

    MerchantServiceAdapter(MerchantService merchants) {
        this.merchants = merchants;
    }

    @Override
    public Optional<Sender> lockSender(SignedPayment asked) {
        CardPayment payment = asked.payment();
        TerminalRequest request = new TerminalRequest(
                payment.terminalId(), payment.merchantId(), asked.text(), asked.terminalSignature());
        return merchants.lockSender(request).map(terminal -> new Sender(terminal.blocked()));
    }

    @Override
    public boolean sent(SignedCollection asked) {
        CardCollection collection = asked.collection();
        return merchants.isProven(
                new MerchantRequest(collection.merchantId(), collection.textToSign(), asked.signature()));
    }
}
