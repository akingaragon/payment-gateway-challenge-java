package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.business.BankException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Business metrics. Bank call latency and status codes are already recorded by Spring's
 * {@code http.client.requests} timer, so they are not duplicated here.
 */
@Component
public class PaymentMetrics {

  static final String PAYMENTS_PROCESSED = "payments.processed";
  static final String BANK_ERRORS = "bank.errors";

  private final MeterRegistry registry;

  public PaymentMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  public void paymentProcessed(PaymentStatus status) {
    Counter.builder(PAYMENTS_PROCESSED)
        .description("Payment requests by outcome")
        .tag("status", status.getName())
        .register(registry)
        .increment();
  }

  public void bankError(BankException exception) {
    Counter.builder(BANK_ERRORS)
        .description("Failed calls to the acquiring bank by type")
        .tag("type", exception.getClass().getSimpleName())
        .register(registry)
        .increment();
  }
}
