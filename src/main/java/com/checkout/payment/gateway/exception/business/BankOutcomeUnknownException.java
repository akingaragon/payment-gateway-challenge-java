package com.checkout.payment.gateway.exception.business;

/**
 * The bank may have processed the payment, but the gateway got no usable decision: the answer
 * timed out, or it arrived without a readable decision. A blind retry could charge the card twice.
 */
public class BankOutcomeUnknownException extends BankException {

  public BankOutcomeUnknownException(String message, Throwable cause) {
    super(message, cause);
  }
}
