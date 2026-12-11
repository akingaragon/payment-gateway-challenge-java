package com.checkout.payment.gateway.dto.response;

import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.enums.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * A processed payment, as returned by both POST and GET. The card is identified only by its last
 * four digits.
 */
public record PaymentResponse(
    UUID id,
    @Schema(allowableValues = {"Authorized", "Declined"}) PaymentStatus status,
    @Schema(example = "8877") String cardNumberLastFour,
    int expiryMonth,
    int expiryYear,
    @Schema(example = "GBP") String currency,
    @Schema(example = "1050") int amount) {

  public static PaymentResponse from(Payment payment) {
    return new PaymentResponse(
        payment.id(),
        payment.status(),
        payment.cardNumberLastFour(),
        payment.expiryMonth(),
        payment.expiryYear(),
        payment.currency().name(),
        payment.amount());
  }
}
