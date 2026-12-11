package com.checkout.payment.gateway.domain;

import com.checkout.payment.gateway.enums.Currency;
import com.checkout.payment.gateway.enums.PaymentStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * A payment that was sent to the acquiring bank. Only the last four card digits are kept: the full
 * card number and the CVV are never stored.
 *
 * <p>The bank's authorization code is kept for later steps such as capture, refunds and
 * reconciliation with the bank. It is empty for a declined payment and is not returned to the
 * merchant, because the specified response fields do not include it.
 */
public record Payment(
    UUID id,
    PaymentStatus status,
    String authorizationCode,
    String cardNumberLastFour,
    int expiryMonth,
    int expiryYear,
    Currency currency,
    int amount,
    Instant createdAt) {
}
