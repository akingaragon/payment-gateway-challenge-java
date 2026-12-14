package com.checkout.payment.gateway.exception.business;

/**
 * The bank did not process the payment: it answered 503, or it could not be reached at all. A
 * retry is safe.
 */
public class BankUnavailableException extends BankException {

  public BankUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
