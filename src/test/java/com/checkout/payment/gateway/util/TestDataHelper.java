package com.checkout.payment.gateway.util;

import com.checkout.payment.gateway.domain.AuthorizationRequest;
import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.dto.request.PostPaymentRequest;
import com.checkout.payment.gateway.enums.Currency;
import com.checkout.payment.gateway.enums.PaymentStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Shared test data. Card numbers follow the bank simulator's rule on the last digit.
 */
public final class TestDataHelper {

  /** Ends in an odd digit: the bank authorizes it. */
  public static final String AUTHORIZED_CARD = "2222405343248877";
  /** Ends in an even digit: the bank declines it. */
  public static final String DECLINED_CARD = "2222405343248878";
  /** Ends in zero: the bank answers 503. */
  public static final String BANK_ERROR_CARD = "2222405343248870";

  public static final int EXPIRY_MONTH = 4;
  public static final int EXPIRY_YEAR = 2030;
  public static final String CURRENCY = "GBP";
  public static final int AMOUNT = 1050;
  public static final String CVV = "123";
  public static final String AUTHORIZATION_CODE = "0bb07405-6d44-4b50-a14f-7ae0beff13ad";

  public static final Instant NOW = Instant.parse("2026-06-15T10:00:00Z");
  public static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private TestDataHelper() {
  }

  public static PostPaymentRequest validRequest() {
    return validRequest(AUTHORIZED_CARD);
  }

  public static PostPaymentRequest validRequest(String cardNumber) {
    return new PostPaymentRequest(cardNumber, EXPIRY_MONTH, EXPIRY_YEAR, CURRENCY, AMOUNT, CVV);
  }

  /** The domain form of {@link #validRequest()}. */
  public static AuthorizationRequest authorizationRequest() {
    return new AuthorizationRequest(AUTHORIZED_CARD, EXPIRY_MONTH, EXPIRY_YEAR, Currency.GBP,
        AMOUNT, CVV);
  }

  public static Payment payment(PaymentStatus status) {
    return new Payment(UUID.randomUUID(), status, AUTHORIZATION_CODE, "8877", EXPIRY_MONTH,
        EXPIRY_YEAR, Currency.GBP, AMOUNT, NOW);
  }

  /** The JSON a merchant sends, with every field supplied as given. */
  public static String requestJson(String cardNumber, Object expiryMonth, Object expiryYear,
      String currency, Object amount, String cvv) {
    return """
        {
          "card_number": "%s",
          "expiry_month": %s,
          "expiry_year": %s,
          "currency": "%s",
          "amount": %s,
          "cvv": "%s"
        }
        """.formatted(cardNumber, expiryMonth, expiryYear, currency, amount, cvv);
  }

  public static String validRequestJson(String cardNumber) {
    return requestJson(cardNumber, EXPIRY_MONTH, EXPIRY_YEAR, CURRENCY, AMOUNT, CVV);
  }
}
