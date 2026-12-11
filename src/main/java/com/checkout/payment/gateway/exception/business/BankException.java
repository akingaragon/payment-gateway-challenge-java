package com.checkout.payment.gateway.exception.business;

/**
 * Base class for failures talking to the acquiring bank. No payment is stored when one is thrown.
 */
public abstract class BankException extends RuntimeException {

  protected BankException(String message, Throwable cause) {
    super(message, cause);
  }
}
