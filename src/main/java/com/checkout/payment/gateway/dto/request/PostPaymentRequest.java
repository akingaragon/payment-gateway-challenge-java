package com.checkout.payment.gateway.dto.request;

import com.checkout.payment.gateway.domain.AuthorizationRequest;
import com.checkout.payment.gateway.domain.CardNumber;
import com.checkout.payment.gateway.enums.Currency;
import com.checkout.payment.gateway.validation.FutureExpiry;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * A merchant's request to process a card payment. Wrapper types are used so that a missing field
 * is reported as missing rather than silently defaulting to zero.
 */
@FutureExpiry
public record PostPaymentRequest(
    @Schema(example = "2222405343248877", description = "14-19 digits")
    @NotBlank(message = "is required")
    @Pattern(regexp = "\\d{14,19}", message = "must be 14-19 digits")
    String cardNumber,

    @Schema(example = "4", description = "1-12")
    @NotNull(message = "is required")
    @Min(value = 1, message = "must be between 1 and 12")
    @Max(value = 12, message = "must be between 1 and 12")
    Integer expiryMonth,

    @Schema(example = "2030", description = "Together with expiry_month, must be in the future")
    @NotNull(message = "is required")
    Integer expiryYear,

    @Schema(example = "GBP", description = "ISO 4217 code: USD, EUR or GBP")
    @NotBlank(message = "is required")
    @Pattern(regexp = "USD|EUR|GBP", message = "must be one of USD, EUR, GBP")
    String currency,

    @Schema(example = "1050", description = "Amount in minor units, e.g. 1050 = 10.50")
    @NotNull(message = "is required")
    @Positive(message = "must be a positive integer in minor units")
    Integer amount,

    @Schema(example = "123", description = "3-4 digits")
    @NotBlank(message = "is required")
    @Pattern(regexp = "\\d{3,4}", message = "must be 3-4 digits")
    String cvv) {

  /**
   * Maps a validated request to the domain. Only call it after validation, which guarantees every
   * field is present and the currency is supported.
   */
  public AuthorizationRequest toAuthorizationRequest() {
    return new AuthorizationRequest(cardNumber, expiryMonth, expiryYear,
        Currency.valueOf(currency), amount, cvv);
  }

  @Override
  public String toString() {
    return "PostPaymentRequest{"
        + "cardNumber=" + CardNumber.mask(cardNumber)
        + ", expiryMonth=" + expiryMonth
        + ", expiryYear=" + expiryYear
        + ", currency=" + currency
        + ", amount=" + amount
        + ", cvv=***"
        + '}';
  }
}
