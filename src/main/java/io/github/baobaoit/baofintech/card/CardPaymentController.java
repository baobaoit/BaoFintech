package io.github.baobaoit.baofintech.card;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.baobaoit.baofintech.card.CardPaymentResult.Accepted;
import io.github.baobaoit.baofintech.card.CardPaymentResult.Refused;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Translates between JSON and the {@code card} function. The JSON has its own records, so that renaming a
 * field inside does not change what terminals send and receive.
 */
@RestController
class CardPaymentController {

    private final CardService cards;
    private final Merchants merchants;
    private final Ledger ledger;

    CardPaymentController(CardService cards, Merchants merchants, Ledger ledger) {
        this.cards = cards;
        this.merchants = merchants;
        this.ledger = ledger;
    }

    record Request(String terminalId, String code, String cardToken, long merchantId, long amount,
            long signedAt, String signature, String terminalSignature) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Response(String status, Long holdId, Refused.Reason reason) {
    }

    // A refusal is also 200: the request was valid, and sending it again would not change the answer.
    @PostMapping("/card-payments")
    Response pay(@RequestBody Request request) {
        CardPayment payment = new CardPayment(request.terminalId(), request.code(),
                new CardToken(request.cardToken()), request.merchantId(), request.amount());
        CardSignature signature = new CardSignature(request.signedAt(), request.signature());
        return switch (cards.pay(new SignedPayment(payment, signature, request.terminalSignature()))) {
            case Accepted accepted -> new Response("ACCEPTED", accepted.holdId(), null);
            case Refused refused -> new Response("REFUSED", null, refused.reason());
        };
    }

    record CollectionRequest(long merchantId, String code, long holdId, long amount, String signature) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record CollectionResponse(String status, Long transactionId, Refused.Reason reason) {
    }

    // Goes past CardService: the bank promised this money, so a card that was locked since does not matter.
    // The proof needs no transaction with the collection, because nothing stops a merchant in between.
    @PostMapping("/card-collections")
    CollectionResponse collect(@RequestBody CollectionRequest request) {
        CardCollection collection = new CardCollection(
                request.merchantId(), request.code(), request.holdId(), request.amount());
        if (!merchants.sent(new SignedCollection(collection, request.signature()))) {
            throw new NotProvenException("MerchantSignature", "merchant is unknown or did not sign this");
        }
        return switch (ledger.collect(collection)) {
            case CardCollectionResult.Accepted accepted ->
                    new CollectionResponse("ACCEPTED", accepted.transactionId(), null);
            case CardCollectionResult.Refused refused ->
                    new CollectionResponse("REFUSED", null, Refused.Reason.NOT_ENOUGH_MONEY);
        };
    }

    @ExceptionHandler
    ProblemDetail explain(IllegalArgumentException wrong) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, wrong.getMessage());
    }

    // HTTP requires the header in every 401. It names what was missing.
    @ExceptionHandler
    ResponseEntity<ProblemDetail> explain(NotProvenException wrong) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header(HttpHeaders.WWW_AUTHENTICATE, wrong.missing())
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, wrong.getMessage()));
    }

    @ExceptionHandler
    ProblemDetail explain(CodeAlreadyUsedException wrong) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, wrong.getMessage());
    }
}
