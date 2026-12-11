package com.checkout.payment.gateway.domain;

import com.checkout.payment.gateway.enums.Currency;

/**
 * A payment the gateway asks the acquiring bank to authorize. It holds the full card number and
 * the CVV, so it is never stored and its {@code toString()} masks them.
 */
public record AuthorizationRequest(
    String cardNumber,
    int expiryMonth,
    int expiryYear,
    Currency currency,
    int amount,
    String cvv) {

  @Override
  public String toString() {
    return "AuthorizationRequest{"
        + "cardNumber=" + CardNumber.mask(cardNumber)
        + ", expiryMonth=" + expiryMonth
        + ", expiryYear=" + expiryYear
        + ", currency=" + currency
        + ", amount=" + amount
        + ", cvv=***"
        + '}';
  }
}
