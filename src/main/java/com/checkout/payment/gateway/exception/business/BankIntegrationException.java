package com.checkout.payment.gateway.exception.business;

/**
 * The bank refused the gateway's request with a 4xx, so it did not process the payment. This points
 * at a bug or a contract change on our side, so it needs a person to look at it.
 */
public class BankIntegrationException extends BankException {

  public BankIntegrationException(String message, Throwable cause) {
    super(message, cause);
  }
}
