package io.github.baobaoit.baofintech.ledger;

/**
 * What every request to move money brings, whatever kind of movement it asks for.
 *
 * @param code names the request, so that sending it again does not move the money again
 * @param reason why the money moves; may differ when the request is sent again
 * @param creator who or what asked for it; may differ when the request is sent again
 */
public record RequestInfo(TransactionCode code, Reason reason, Creator creator) {

    public RequestInfo {
        if (code == null || reason == null || creator == null) {
            throw new IllegalArgumentException("code, reason and creator are required");
        }
    }
}
