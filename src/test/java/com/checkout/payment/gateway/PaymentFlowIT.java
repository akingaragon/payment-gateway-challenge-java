package com.checkout.payment.gateway;

import static com.checkout.payment.gateway.util.TestDataHelper.AUTHORIZATION_CODE;
import static com.checkout.payment.gateway.util.TestDataHelper.AUTHORIZED_CARD;
import static com.checkout.payment.gateway.util.TestDataHelper.BANK_ERROR_CARD;
import static com.checkout.payment.gateway.util.TestDataHelper.CVV;
import static com.checkout.payment.gateway.util.TestDataHelper.DECLINED_CARD;
import static com.checkout.payment.gateway.util.TestDataHelper.FIXED_CLOCK;
import static com.checkout.payment.gateway.util.TestDataHelper.requestJson;
import static com.checkout.payment.gateway.util.TestDataHelper.validRequestJson;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serviceUnavailable;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.time.Clock;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * End-to-end through the whole application, with WireMock playing the bank the same way the
 * simulator does: odd last digit authorizes, even declines, zero answers 503. The clock is pinned,
 * so the test cards' expiry date never makes the suite fail.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability
@ExtendWith(OutputCaptureExtension.class)
class PaymentFlowIT {

  private static final String PAYMENTS = "/api/v1/payments";
  private static final String BANK_PAYMENTS = "/payments";

  @RegisterExtension
  static WireMockExtension bank = WireMockExtension.newInstance()
      .options(wireMockConfig().dynamicPort())
      .build();

  @Autowired
  private MockMvc mvc;

  @TestConfiguration
  static class FixedClockConfig {

    @Bean
    @Primary
    Clock fixedClock() {
      return FIXED_CLOCK;
    }
  }

  @DynamicPropertySource
  static void bankProperties(DynamicPropertyRegistry registry) {
    registry.add("gateway.bank.base-url", bank::baseUrl);
  }

  @BeforeEach
  void stubBankLikeSimulator() {
    bank.stubFor(post(BANK_PAYMENTS)
        .withRequestBody(matchingJsonPath("$.card_number", matching(".*[13579]")))
        .willReturn(okJson("""
            {"authorized": true, "authorization_code": "%s"}""".formatted(AUTHORIZATION_CODE))));
    bank.stubFor(post(BANK_PAYMENTS)
        .withRequestBody(matchingJsonPath("$.card_number", matching(".*[2468]")))
        .willReturn(okJson("""
            {"authorized": false, "authorization_code": ""}""")));
    bank.stubFor(post(BANK_PAYMENTS)
        .withRequestBody(matchingJsonPath("$.card_number", matching(".*0")))
        .willReturn(serviceUnavailable()));
  }

  @Test
  void authorizedPayment_canBeRetrieved() throws Exception {
    MvcResult created = postPayment(validRequestJson(AUTHORIZED_CARD))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andReturn();
    String location = created.getResponse().getHeader("Location");

    mvc.perform(get(location))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("8877"))
        .andExpect(jsonPath("$.authorization_code").doesNotExist())
        .andExpect(content().string(not(containsString(AUTHORIZED_CARD))));

    bank.verify(postRequestedFor(urlEqualTo(BANK_PAYMENTS)).withRequestBody(equalToJson("""
        {
          "card_number": "%s",
          "expiry_date": "04/2030",
          "currency": "GBP",
          "amount": 1050,
          "cvv": "%s"
        }""".formatted(AUTHORIZED_CARD, CVV))));
  }

  @Test
  void declinedPayment_canBeRetrieved() throws Exception {
    MvcResult created = postPayment(validRequestJson(DECLINED_CARD))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("Declined"))
        .andReturn();

    mvc.perform(get(created.getResponse().getHeader("Location")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Declined"))
        .andExpect(jsonPath("$.card_number_last_four").value("8878"));
  }

  @Test
  void rejectedPayment_neverReachesBankAndIsLogged(CapturedOutput output) throws Exception {
    postPayment(requestJson(AUTHORIZED_CARD, 13, 2030, "GBP", 1050, CVV))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.payment_status").value("Rejected"));

    bank.verify(0, anyRequestedFor(anyUrl()));
    assertTrue(output.getAll().contains("Payment rejected: fields=[expiry_month]"),
        "a rejection must be logged with its field names");
  }

  @Test
  void bankUnavailable_returnsBadGateway() throws Exception {
    postPayment(validRequestJson(BANK_ERROR_CARD))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.title").value("Acquiring bank unavailable"));
  }

  @ParameterizedTest(name = "bank answers {0}")
  @ValueSource(strings = {"{\"authorized\": 2}", "{\"authorized\": \"true\"}"})
  void malformedBankDecision_returnsOutcomeUnknown(String bankAnswer) throws Exception {
    bank.stubFor(post(BANK_PAYMENTS).willReturn(okJson(bankAnswer)));

    postPayment(validRequestJson(AUTHORIZED_CARD))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.type").value("/problems/bank-outcome-unknown"));
  }

  @Test
  void payment_propagatesTraceToBank() throws Exception {
    postPayment(validRequestJson(AUTHORIZED_CARD))
        .andExpect(status().isCreated());

    bank.verify(postRequestedFor(urlEqualTo(BANK_PAYMENTS))
        .withHeader("traceparent", matching("00-[0-9a-f]{32}-[0-9a-f]{16}-0[01]")));
  }

  @Test
  void payment_isCountedInPrometheusMetrics() throws Exception {
    postPayment(validRequestJson(DECLINED_CARD)).andExpect(status().isCreated());

    mvc.perform(get("/actuator/prometheus"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("payments_processed_total{")))
        .andExpect(content().string(containsString("status=\"Declined\"")));
  }

  @Test
  void apiDocs_matchTheSnakeCaseContract() throws Exception {
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.components.schemas.PostPaymentRequest.properties.card_number")
            .exists())
        .andExpect(jsonPath("$.components.schemas.PaymentResponse.properties.card_number_last_four")
            .exists())
        .andExpect(jsonPath("$.components.schemas.PostPaymentRequest.properties.cardNumber")
            .doesNotExist())
        // Error responses carry no schema rather than a misleading one; README shows their shape.
        .andExpect(jsonPath("$.paths['/api/v1/payments'].post.responses['400'].content")
            .doesNotExist());
  }

  @Test
  void healthProbes_areUp() throws Exception {
    mvc.perform(get("/actuator/health/readiness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  void logs_neverContainCardNumberOrCvv(CapturedOutput output) throws Exception {
    postPayment(validRequestJson(AUTHORIZED_CARD)).andExpect(status().isCreated());
    postPayment(validRequestJson(BANK_ERROR_CARD)).andExpect(status().isBadGateway());
    postPayment(requestJson(AUTHORIZED_CARD, 1, 2020, "GBP", 1050, CVV))
        .andExpect(status().isBadRequest());

    String logs = output.getAll();
    assertTrue(logs.contains("Payment processed"), "expected the payment to be logged");
    assertFalse(logs.contains(AUTHORIZED_CARD), "card number leaked into logs");
    assertFalse(logs.contains(BANK_ERROR_CARD), "card number leaked into logs");
    assertFalse(Pattern.compile("cvv\\W{0,3}\\d{3,4}").matcher(logs).find(),
        "CVV leaked into logs");
  }

  private ResultActions postPayment(String body) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.post(PAYMENTS)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body));
  }
}
