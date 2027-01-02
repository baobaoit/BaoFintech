package io.github.baobaoit.baofintech.merchant;

/**
 * A terminal that has proven who it is.
 *
 * @param id names the terminal
 * @param blocked whether the bank stopped its new payments, for example because it was stolen
 */
public record Terminal(String id, boolean blocked) {
}
