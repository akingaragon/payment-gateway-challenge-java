package com.checkout.payment.gateway.client.bank;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

// Boolean, not boolean: a missing decision must stay null instead of silently becoming Declined.
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record BankPaymentResponse(Boolean authorized, String authorizationCode) {

}
