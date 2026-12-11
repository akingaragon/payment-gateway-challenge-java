package com.checkout.payment.gateway.enums;

/**
 * ISO 4217 currencies the gateway accepts. The challenge asks to validate against no more than
 * three codes, so supporting a new currency is a deliberate code change: add it here and to the
 * currency pattern in {@code PostPaymentRequest}.
 */
public enum Currency {
  USD,
  EUR,
  GBP
}
