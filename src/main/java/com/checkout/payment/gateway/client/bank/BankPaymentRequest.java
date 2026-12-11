package com.checkout.payment.gateway.client.bank;

import com.checkout.payment.gateway.domain.AuthorizationRequest;
import com.checkout.payment.gateway.domain.CardNumber;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record BankPaymentRequest(
    String cardNumber,
    String expiryDate,
    String currency,
    int amount,
    String cvv) {

  public static BankPaymentRequest from(AuthorizationRequest request) {
    return new BankPaymentRequest(
        request.cardNumber(),
        String.format("%02d/%d", request.expiryMonth(), request.expiryYear()),
        request.currency().name(),
        request.amount(),
        request.cvv());
  }

  @Override
  public String toString() {
    return "BankPaymentRequest{"
        + "cardNumber=" + CardNumber.mask(cardNumber)
        + ", expiryDate=" + expiryDate
        + ", currency=" + currency
        + ", amount=" + amount
        + ", cvv=***"
        + '}';
  }
}
