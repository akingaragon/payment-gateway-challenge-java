package com.checkout.payment.gateway.validation;

import static com.checkout.payment.gateway.util.TestDataHelper.AMOUNT;
import static com.checkout.payment.gateway.util.TestDataHelper.AUTHORIZED_CARD;
import static com.checkout.payment.gateway.util.TestDataHelper.CURRENCY;
import static com.checkout.payment.gateway.util.TestDataHelper.CVV;
import static com.checkout.payment.gateway.util.TestDataHelper.EXPIRY_MONTH;
import static com.checkout.payment.gateway.util.TestDataHelper.EXPIRY_YEAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.checkout.payment.gateway.dto.request.PostPaymentRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorFactory;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Covers every validation rule of a payment request against a pinned clock, without starting
 * Spring.
 */
class PostPaymentRequestValidationTest {

  private static final Clock JUNE_2026 = clockAt("2026-06-15T10:00:00Z");
  private static final Clock LAST_SECOND_OF_2026 = clockAt("2026-12-31T23:59:59Z");

  @Test
  void validate_acceptsValidRequest() {
    assertTrue(validate(request(EXPIRY_MONTH, EXPIRY_YEAR), JUNE_2026).isEmpty());
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidRequests")
  void validate_rejectsInvalidField(String description, PostPaymentRequest request,
      String expectedField) {
    Set<String> fields = violatedFields(validate(request, JUNE_2026));

    assertEquals(Set.of(expectedField), fields);
  }

  static Stream<Arguments> invalidRequests() {
    return Stream.of(
        invalid("card number missing", withCard(null), "cardNumber"),
        invalid("card number 13 digits", withCard("2222405343248"), "cardNumber"),
        invalid("card number 20 digits", withCard("22224053432488771234"), "cardNumber"),
        invalid("card number with letters", withCard("2222405343a48877"), "cardNumber"),
        invalid("card number with spaces", withCard("2222 4053 4324 8877"), "cardNumber"),
        invalid("expiry month missing", request(null, EXPIRY_YEAR), "expiryMonth"),
        invalid("expiry month 0", request(0, EXPIRY_YEAR), "expiryMonth"),
        invalid("expiry month 13", request(13, EXPIRY_YEAR), "expiryMonth"),
        invalid("expiry year missing", request(EXPIRY_MONTH, null), "expiryYear"),
        invalid("expiry year absurdly large", request(1, Integer.MAX_VALUE), "expiryYear"),
        invalid("currency missing", withCurrency(null), "currency"),
        invalid("currency lowercase", withCurrency("gbp"), "currency"),
        invalid("currency unsupported", withCurrency("JPY"), "currency"),
        invalid("currency too long", withCurrency("GBPX"), "currency"),
        invalid("amount missing", withAmount(null), "amount"),
        invalid("amount zero", withAmount(0), "amount"),
        invalid("amount negative", withAmount(-1), "amount"),
        invalid("cvv missing", withCvv(null), "cvv"),
        invalid("cvv 2 digits", withCvv("12"), "cvv"),
        invalid("cvv 5 digits", withCvv("12345"), "cvv"),
        invalid("cvv with letters", withCvv("12a"), "cvv"));
  }

  @Test
  void validate_acceptsFourDigitCvvWithLeadingZero() {
    assertTrue(validate(withCvv("0123"), JUNE_2026).isEmpty());
  }

  @Nested
  class Expiry {

    @ParameterizedTest(name = "{0}/{1} is valid in June 2026")
    @CsvSource({"6, 2026", "7, 2026", "1, 2027"})
    void validate_acceptsCurrentOrFutureMonth(int month, int year) {
      assertTrue(validate(request(month, year), JUNE_2026).isEmpty());
    }

    @ParameterizedTest(name = "{0}/{1} is expired in June 2026")
    @CsvSource({"5, 2026", "12, 2025", "6, 2025"})
    void validate_rejectsPastMonth(int month, int year) {
      assertEquals(Set.of("expiryYear"), violatedFields(validate(request(month, year), JUNE_2026)));
    }

    @Test
    void validate_acceptsDecemberOnLastSecondOfTheYear() {
      assertTrue(validate(request(12, 2026), LAST_SECOND_OF_2026).isEmpty());
    }

    @Test
    void validate_rejectsNovemberOnLastSecondOfTheYear() {
      assertEquals(Set.of("expiryYear"),
          violatedFields(validate(request(11, 2026), LAST_SECOND_OF_2026)));
    }
  }

  private static Set<ConstraintViolation<PostPaymentRequest>> validate(PostPaymentRequest request,
      Clock clock) {
    try (ValidatorFactory factory = validatorFactory(clock)) {
      Validator validator = factory.getValidator();
      return validator.validate(request);
    }
  }

  /** Creates validators the way Spring does, handing the clock to the expiry validator. */
  private static ValidatorFactory validatorFactory(Clock clock) {
    ConstraintValidatorFactory defaults = Validation.byDefaultProvider().configure()
        .getDefaultConstraintValidatorFactory();
    ConstraintValidatorFactory withClock = new ConstraintValidatorFactory() {
      @Override
      public <T extends ConstraintValidator<?, ?>> T getInstance(Class<T> key) {
        if (key == FutureExpiryValidator.class) {
          return key.cast(new FutureExpiryValidator(clock));
        }
        return defaults.getInstance(key);
      }

      @Override
      public void releaseInstance(ConstraintValidator<?, ?> instance) {
        defaults.releaseInstance(instance);
      }
    };
    return Validation.byDefaultProvider().configure()
        .constraintValidatorFactory(withClock)
        .buildValidatorFactory();
  }

  private static Set<String> violatedFields(Set<ConstraintViolation<PostPaymentRequest>> result) {
    return result.stream()
        .map(violation -> violation.getPropertyPath().toString())
        .collect(Collectors.toSet());
  }

  private static Arguments invalid(String description, PostPaymentRequest request, String field) {
    return Arguments.of(description, request, field);
  }

  private static PostPaymentRequest request(Integer month, Integer year) {
    return new PostPaymentRequest(AUTHORIZED_CARD, month, year, CURRENCY, AMOUNT, CVV);
  }

  private static PostPaymentRequest withCard(String cardNumber) {
    return new PostPaymentRequest(cardNumber, EXPIRY_MONTH, EXPIRY_YEAR, CURRENCY, AMOUNT, CVV);
  }

  private static PostPaymentRequest withCurrency(String currency) {
    return new PostPaymentRequest(AUTHORIZED_CARD, EXPIRY_MONTH, EXPIRY_YEAR, currency, AMOUNT,
        CVV);
  }

  private static PostPaymentRequest withAmount(Integer amount) {
    return new PostPaymentRequest(AUTHORIZED_CARD, EXPIRY_MONTH, EXPIRY_YEAR, CURRENCY, amount,
        CVV);
  }

  private static PostPaymentRequest withCvv(String cvv) {
    return new PostPaymentRequest(AUTHORIZED_CARD, EXPIRY_MONTH, EXPIRY_YEAR, CURRENCY, AMOUNT,
        cvv);
  }

  private static Clock clockAt(String instant) {
    return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
  }
}
