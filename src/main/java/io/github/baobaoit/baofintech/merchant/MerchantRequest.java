package io.github.baobaoit.baofintech.merchant;

/**
 * What somebody sent in the name of a merchant.
 *
 * @param merchantId names the merchant
 * @param text what the merchant signed
 * @param signature the signature as Base64
 */
public record MerchantRequest(long merchantId, String text, String signature) {
}
