package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.client.bank.AcquiringBankClient;
import com.checkout.payment.gateway.domain.AuthorizationRequest;
import com.checkout.payment.gateway.domain.AuthorizationResult;
import com.checkout.payment.gateway.domain.CardNumber;
import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.dto.request.PostPaymentRequest;
import com.checkout.payment.gateway.dto.response.PaymentResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.business.BankException;
import com.checkout.payment.gateway.exception.business.PaymentNotFoundException;
import com.checkout.payment.gateway.repository.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

  private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

  private final AcquiringBankClient bankClient;
  private final PaymentRepository paymentRepository;
  private final PaymentMetrics paymentMetrics;
  private final Clock clock;

  public PaymentService(AcquiringBankClient bankClient, PaymentRepository paymentRepository,
      PaymentMetrics paymentMetrics, Clock clock) {
    this.bankClient = bankClient;
    this.paymentRepository = paymentRepository;
    this.paymentMetrics = paymentMetrics;
    this.clock = clock;
  }

  /**
   * Sends a validated payment to the bank and stores the outcome. Nothing is stored when the bank
   * call fails, because no payment outcome exists to report.
   */
  public PaymentResponse processPayment(PostPaymentRequest request) {
    AuthorizationRequest authorization = request.toAuthorizationRequest();
    AuthorizationResult result = authorize(authorization);
    PaymentStatus status = result.authorized()
        ? PaymentStatus.AUTHORIZED
        : PaymentStatus.DECLINED;

    Payment payment = new Payment(
        UUID.randomUUID(),
        status,
        result.authorizationCode(),
        CardNumber.lastFour(authorization.cardNumber()),
        authorization.expiryMonth(),
        authorization.expiryYear(),
        authorization.currency(),
        authorization.amount(),
        Instant.now(clock));
    paymentRepository.save(payment);
    paymentMetrics.paymentProcessed(status);

    log.info("Payment processed: id={}, status={}, currency={}, amount={}", payment.id(),
        status.getName(), payment.currency(), payment.amount());
    return PaymentResponse.from(payment);
  }

  public PaymentResponse getPayment(UUID id) {
    return paymentRepository.findById(id)
        .map(PaymentResponse::from)
        .orElseThrow(() -> new PaymentNotFoundException(id));
  }

  private AuthorizationResult authorize(AuthorizationRequest authorization) {
    try {
      return bankClient.authorize(authorization);
    } catch (BankException e) {
      paymentMetrics.bankError(e);
      throw e;
    }
  }
}
