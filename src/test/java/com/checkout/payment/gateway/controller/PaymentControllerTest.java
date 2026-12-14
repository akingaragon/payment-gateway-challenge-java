package com.checkout.payment.gateway.controller;

import static com.checkout.payment.gateway.util.TestDataHelper.AMOUNT;
import static com.checkout.payment.gateway.util.TestDataHelper.AUTHORIZED_CARD;
import static com.checkout.payment.gateway.util.TestDataHelper.CURRENCY;
import static com.checkout.payment.gateway.util.TestDataHelper.CVV;
import static com.checkout.payment.gateway.util.TestDataHelper.EXPIRY_MONTH;
import static com.checkout.payment.gateway.util.TestDataHelper.EXPIRY_YEAR;
import static com.checkout.payment.gateway.util.TestDataHelper.requestJson;
import static com.checkout.payment.gateway.util.TestDataHelper.validRequestJson;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.dto.response.PaymentResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.business.BankException;
import com.checkout.payment.gateway.exception.business.BankIntegrationException;
import com.checkout.payment.gateway.exception.business.BankOutcomeUnknownException;
import com.checkout.payment.gateway.exception.business.BankUnavailableException;
import com.checkout.payment.gateway.exception.business.PaymentNotFoundException;
import com.checkout.payment.gateway.service.PaymentMetrics;
import com.checkout.payment.gateway.service.PaymentService;
import com.checkout.payment.gateway.util.TestDataHelper;
import java.time.Clock;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The HTTP contract: status codes, JSON shape and problem responses, with the service mocked.
 */
@WebMvcTest(PaymentController.class)
class PaymentControllerTest {

  private static final String PAYMENTS = "/api/v1/payments";

  @Autowired
  private MockMvc mvc;

  @MockitoBean
  private PaymentService paymentService;
  @MockitoBean
  private PaymentMetrics paymentMetrics;

  @TestConfiguration
  static class FixedClockConfig {

    @Bean
    Clock clock() {
      return TestDataHelper.FIXED_CLOCK;
    }
  }

  @Test
  void processPayment_returnsCreatedPaymentInSnakeCase() throws Exception {
    PaymentResponse payment =
        PaymentResponse.from(TestDataHelper.payment(PaymentStatus.AUTHORIZED));
    when(paymentService.processPayment(any())).thenReturn(payment);

    postPayment(validRequestJson(AUTHORIZED_CARD))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", endsWith(PAYMENTS + "/" + payment.id())))
        .andExpect(jsonPath("$.id").value(payment.id().toString()))
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("8877"))
        .andExpect(jsonPath("$.expiry_month").value(EXPIRY_MONTH))
        .andExpect(jsonPath("$.expiry_year").value(EXPIRY_YEAR))
        .andExpect(jsonPath("$.currency").value(CURRENCY))
        .andExpect(jsonPath("$.amount").value(AMOUNT))
        .andExpect(content().string(not(containsString(AUTHORIZED_CARD))))
        .andExpect(content().string(not(containsString("cvv"))));
  }

  @Test
  void processPayment_rejectsAndListsEveryInvalidField() throws Exception {
    postPayment(requestJson(AUTHORIZED_CARD, 1, 2020, "JPY", AMOUNT, "12"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("/problems/payment-rejected"))
        .andExpect(jsonPath("$.title").value("Payment rejected"))
        .andExpect(jsonPath("$.payment_status").value("Rejected"))
        .andExpect(jsonPath("$.errors", hasSize(3)))
        .andExpect(jsonPath("$.errors[0].field").value("currency"))
        .andExpect(jsonPath("$.errors[1].field").value("cvv"))
        .andExpect(jsonPath("$.errors[2].field").value("expiry_year"));

    verifyNoInteractions(paymentService);
    verify(paymentMetrics).paymentProcessed(PaymentStatus.REJECTED);
  }

  @Test
  void processPayment_doesNotEchoRejectedCardNumber() throws Exception {
    String tooLongCard = AUTHORIZED_CARD + "12345";

    postPayment(validRequestJson(tooLongCard))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("card_number"))
        .andExpect(content().string(not(containsString(tooLongCard))));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unreadableBodies")
  void processPayment_rejectsUnreadableBody(String description, String body, String field)
      throws Exception {
    postPayment(body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.payment_status").value("Rejected"))
        .andExpect(jsonPath("$.errors[0].field").value(field));

    verifyNoInteractions(paymentService);
  }

  static Stream<Arguments> unreadableBodies() {
    return Stream.of(
        Arguments.of("malformed JSON", "{\"card_number\": ", "body"),
        Arguments.of("empty body", "", "body"),
        Arguments.of("month is text",
            requestJson(AUTHORIZED_CARD, "\"april\"", EXPIRY_YEAR, CURRENCY, AMOUNT, CVV),
            "expiry_month"),
        Arguments.of("amount has decimals",
            requestJson(AUTHORIZED_CARD, EXPIRY_MONTH, EXPIRY_YEAR, CURRENCY, "10.50", CVV),
            "amount"),
        Arguments.of("amount is text",
            requestJson(AUTHORIZED_CARD, EXPIRY_MONTH, EXPIRY_YEAR, CURRENCY, "\"1050\"", CVV),
            "amount"),
        Arguments.of("JSON after the payment", validRequestJson(AUTHORIZED_CARD) + "{}", "body"));
  }

  @ParameterizedTest(name = "{0} -> {1}")
  @MethodSource("bankFailures")
  void processPayment_mapsBankFailureToTypedProblem(BankException failure, String type,
      String title) throws Exception {
    when(paymentService.processPayment(any())).thenThrow(failure);

    postPayment(validRequestJson(AUTHORIZED_CARD))
        .andExpect(status().isBadGateway())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value(type))
        .andExpect(jsonPath("$.title").value(title));
  }

  static Stream<Arguments> bankFailures() {
    return Stream.of(
        Arguments.of(new BankUnavailableException("down", null), "/problems/bank-unavailable",
            "Acquiring bank unavailable"),
        Arguments.of(new BankIntegrationException("bug", null), "/problems/bank-error",
            "Acquiring bank error"),
        Arguments.of(new BankOutcomeUnknownException("timeout", null),
            "/problems/bank-outcome-unknown", "Payment outcome unknown"));
  }

  @Test
  void getPayment_returnsPayment() throws Exception {
    PaymentResponse payment = PaymentResponse.from(TestDataHelper.payment(PaymentStatus.DECLINED));
    when(paymentService.getPayment(payment.id())).thenReturn(payment);

    mvc.perform(get(PAYMENTS + "/" + payment.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(payment.id().toString()))
        .andExpect(jsonPath("$.status").value("Declined"))
        .andExpect(jsonPath("$.card_number_last_four").value("8877"));
  }

  @Test
  void getPayment_returnsNotFoundProblem() throws Exception {
    UUID id = UUID.randomUUID();
    when(paymentService.getPayment(id)).thenThrow(new PaymentNotFoundException(id));

    mvc.perform(get(PAYMENTS + "/" + id))
        .andExpect(status().isNotFound())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("/problems/payment-not-found"))
        .andExpect(jsonPath("$.title").value("Payment not found"));
  }

  @Test
  void getPayment_returnsBadRequestForMalformedId() throws Exception {
    mvc.perform(get(PAYMENTS + "/not-a-uuid"))
        .andExpect(status().isBadRequest());
  }

  private ResultActions postPayment(String body) throws Exception {
    return mvc.perform(post(PAYMENTS)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body));
  }
}
