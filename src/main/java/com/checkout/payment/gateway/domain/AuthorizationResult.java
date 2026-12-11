package com.checkout.payment.gateway.domain;

/**
 * The acquiring bank's decision. The authorization code is empty when the payment is declined.
 */
public record AuthorizationResult(boolean authorized, String authorizationCode) {
}
