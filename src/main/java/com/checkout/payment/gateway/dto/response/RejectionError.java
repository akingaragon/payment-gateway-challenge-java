package com.checkout.payment.gateway.dto.response;

/**
 * One reason a payment request was rejected, keyed by the JSON field name the merchant sent.
 */
public record RejectionError(String field, String message) {
}
