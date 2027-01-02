package io.github.baobaoit.baofintech.merchant;

/**
 * What somebody sent in the name of a terminal.
 *
 * @param terminalId names the terminal; the caller has checked that the database can store it
 * @param merchantId the merchant that the request is for
 * @param text what the terminal signed
 * @param signature the signature as Base64
 */
public record TerminalRequest(String terminalId, long merchantId, String text, String signature) {
}
