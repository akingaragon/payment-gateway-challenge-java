package com.checkout.payment.gateway.exception.business;

/**
 * The bank answered 503, or the call failed in another way such as a timeout or no connection.
 */
public class BankUnavailableException extends BankException {

  public BankUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
