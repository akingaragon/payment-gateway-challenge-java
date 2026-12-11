package com.checkout.payment.gateway.domain;

/**
 * Helpers for handling a primary account number (PAN) safely. The full PAN is only ever held in
 * memory for the duration of the bank call; anything that is stored, logged or returned goes
 * through these methods.
 */
public final class CardNumber {

  private static final int VISIBLE_DIGITS = 4;

  private CardNumber() {
  }

  public static String lastFour(String cardNumber) {
    if (cardNumber == null || cardNumber.length() < VISIBLE_DIGITS) {
      throw new IllegalArgumentException("Card number must have at least 4 digits");
    }
    return cardNumber.substring(cardNumber.length() - VISIBLE_DIGITS);
  }

  /**
   * Masks everything but the last four digits, for use in {@code toString()} methods. Never throws,
   * so it is safe to call on unvalidated input.
   */
  public static String mask(String cardNumber) {
    if (cardNumber == null) {
      return null;
    }
    if (cardNumber.length() <= VISIBLE_DIGITS) {
      return "*".repeat(cardNumber.length());
    }
    int hidden = cardNumber.length() - VISIBLE_DIGITS;
    return "*".repeat(hidden) + cardNumber.substring(hidden);
  }
}
