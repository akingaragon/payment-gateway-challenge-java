package com.checkout.payment.gateway.validation;

import com.checkout.payment.gateway.dto.request.PostPaymentRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.YearMonth;

/**
 * Validates {@link FutureExpiry}. Spring creates this validator as a bean, so the {@link Clock} is
 * injected and tests can pin "now".
 */
public class FutureExpiryValidator
    implements ConstraintValidator<FutureExpiry, PostPaymentRequest> {

  private final Clock clock;

  public FutureExpiryValidator(Clock clock) {
    this.clock = clock;
  }

  @Override
  public boolean isValid(PostPaymentRequest request, ConstraintValidatorContext context) {
    if (request == null) {
      return true;
    }
    Integer month = request.expiryMonth();
    Integer year = request.expiryYear();
    // Missing or out-of-range months are reported by the field constraints.
    if (month == null || year == null || month < 1 || month > 12) {
      return true;
    }
    if (isCurrentOrFuture(year, month)) {
      return true;
    }
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
        .addPropertyNode("expiryYear")
        .addConstraintViolation();
    return false;
  }

  private boolean isCurrentOrFuture(int year, int month) {
    try {
      return !YearMonth.of(year, month).isBefore(YearMonth.now(clock));
    } catch (DateTimeException e) {
      return false;
    }
  }
}
