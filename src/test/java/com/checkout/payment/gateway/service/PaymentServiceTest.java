package com.checkout.payment.gateway.service;

import static com.checkout.payment.gateway.util.TestDataHelper.AMOUNT;
import static com.checkout.payment.gateway.util.TestDataHelper.AUTHORIZATION_CODE;
import static com.checkout.payment.gateway.util.TestDataHelper.EXPIRY_MONTH;
import static com.checkout.payment.gateway.util.TestDataHelper.EXPIRY_YEAR;
import static com.checkout.payment.gateway.util.TestDataHelper.FIXED_CLOCK;
import static com.checkout.payment.gateway.util.TestDataHelper.NOW;
import static com.checkout.payment.gateway.util.TestDataHelper.authorizationRequest;
import static com.checkout.payment.gateway.util.TestDataHelper.validRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.client.bank.AcquiringBankClient;
import com.checkout.payment.gateway.domain.AuthorizationResult;
import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.dto.request.PostPaymentRequest;
import com.checkout.payment.gateway.dto.response.PaymentResponse;
import com.checkout.payment.gateway.enums.Currency;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.business.BankException;
import com.checkout.payment.gateway.exception.business.BankIntegrationException;
import com.checkout.payment.gateway.exception.business.BankOutcomeUnknownException;
import com.checkout.payment.gateway.exception.business.BankUnavailableException;
import com.checkout.payment.gateway.exception.business.PaymentNotFoundException;
import com.checkout.payment.gateway.repository.PaymentRepository;
import com.checkout.payment.gateway.util.TestDataHelper;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

  @Mock
  private AcquiringBankClient bankClient;
  @Mock
  private PaymentRepository paymentRepository;
  @Mock
  private PaymentMetrics paymentMetrics;

  private PaymentService paymentService;

  @BeforeEach
  void setUp() {
    paymentService = new PaymentService(bankClient, paymentRepository, paymentMetrics, FIXED_CLOCK);
  }

  @ParameterizedTest(name = "bank authorized={0} -> {1}")
  @CsvSource({"true, AUTHORIZED", "false, DECLINED"})
  void processPayment_storesBankDecision(boolean authorized, PaymentStatus status) {
    when(bankClient.authorize(any()))
        .thenReturn(new AuthorizationResult(authorized, AUTHORIZATION_CODE));

    PaymentResponse response = paymentService.processPayment(validRequest());

    Payment stored = capturedPayment();
    assertEquals(new Payment(stored.id(), status, AUTHORIZATION_CODE, "8877", EXPIRY_MONTH,
        EXPIRY_YEAR, Currency.GBP, AMOUNT, NOW), stored);
    assertEquals(PaymentResponse.from(stored), response);
    verify(paymentMetrics).paymentProcessed(status);
  }

  @Test
  void processPayment_sendsFullCardDetailsToBank() {
    when(bankClient.authorize(any()))
        .thenReturn(new AuthorizationResult(true, AUTHORIZATION_CODE));

    paymentService.processPayment(validRequest());

    verify(bankClient).authorize(authorizationRequest());
  }

  @ParameterizedTest
  @MethodSource("bankFailures")
  void processPayment_storesNothingWhenBankFails(BankException failure) {
    when(bankClient.authorize(any())).thenThrow(failure);
    PostPaymentRequest request = validRequest();

    BankException thrown = assertThrows(BankException.class,
        () -> paymentService.processPayment(request));

    assertSame(failure, thrown);
    verifyNoInteractions(paymentRepository);
    verify(paymentMetrics).bankError(failure);
  }

  static Stream<BankException> bankFailures() {
    return Stream.of(
        new BankUnavailableException("down", null),
        new BankIntegrationException("bad request", null),
        new BankOutcomeUnknownException("timeout", null));
  }

  @Test
  void getPayment_returnsStoredPayment() {
    Payment payment = TestDataHelper.payment(PaymentStatus.AUTHORIZED);
    when(paymentRepository.findById(payment.id())).thenReturn(Optional.of(payment));

    assertEquals(PaymentResponse.from(payment), paymentService.getPayment(payment.id()));
  }

  @Test
  void getPayment_throwsWhenUnknown() {
    UUID id = UUID.randomUUID();
    when(paymentRepository.findById(id)).thenReturn(Optional.empty());

    assertThrows(PaymentNotFoundException.class, () -> paymentService.getPayment(id));
  }

  private Payment capturedPayment() {
    ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
    verify(paymentRepository).save(captor.capture());
    return captor.getValue();
  }
}
