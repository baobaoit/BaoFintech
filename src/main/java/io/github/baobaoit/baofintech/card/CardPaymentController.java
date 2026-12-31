package io.github.baobaoit.baofintech.card;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.baobaoit.baofintech.card.CardPaymentResult.Accepted;
import io.github.baobaoit.baofintech.card.CardPaymentResult.Refused;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Translates between JSON and {@link CardService}. The JSON has its own records, so that renaming a
 * field inside does not change what terminals send and receive.
 */
@RestController
class CardPaymentController {

    private final CardService cards;

    CardPaymentController(CardService cards) {
        this.cards = cards;
    }

    record Request(String terminalId, String code, String cardToken, long merchantId, long amount,
            long signedAt, String signature) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Response(String status, Long holdId, Refused.Reason reason) {
    }

    // A refusal is also 200: the request was valid, and sending it again would not change the answer.
    @PostMapping("/card-payments")
    Response pay(@RequestBody Request request) {
        CardPayment payment = new CardPayment(request.terminalId(), request.code(),
                new CardToken(request.cardToken()), request.merchantId(), request.amount());
        return switch (cards.pay(payment, new CardSignature(request.signedAt(), request.signature()))) {
            case Accepted accepted -> new Response("ACCEPTED", accepted.holdId(), null);
            case Refused refused -> new Response("REFUSED", null, refused.reason());
        };
    }

    @ExceptionHandler
    ProblemDetail explain(IllegalArgumentException wrong) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, wrong.getMessage());
    }

    @ExceptionHandler
    ProblemDetail explain(CodeAlreadyUsedException wrong) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, wrong.getMessage());
    }
}
