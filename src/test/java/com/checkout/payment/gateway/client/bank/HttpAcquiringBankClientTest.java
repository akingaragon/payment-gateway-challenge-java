package com.checkout.payment.gateway.client.bank;

import static com.checkout.payment.gateway.util.TestDataHelper.AUTHORIZATION_CODE;
import static com.checkout.payment.gateway.util.TestDataHelper.AUTHORIZED_CARD;
import static com.checkout.payment.gateway.util.TestDataHelper.authorizationRequest;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serviceUnavailable;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.checkout.payment.gateway.config.BankProperties;
import com.checkout.payment.gateway.config.RestClientConfig;
import com.checkout.payment.gateway.domain.AuthorizationRequest;
import com.checkout.payment.gateway.domain.AuthorizationResult;
import com.checkout.payment.gateway.exception.business.BankException;
import com.checkout.payment.gateway.exception.business.BankIntegrationException;
import com.checkout.payment.gateway.exception.business.BankOutcomeUnknownException;
import com.checkout.payment.gateway.exception.business.BankUnavailableException;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

/**
 * Checks the bank contract and how each kind of failure is classified, against a stubbed bank.
 */
class HttpAcquiringBankClientTest {

  private static final String PAYMENTS = "/payments";
  private static final Duration READ_TIMEOUT = Duration.ofMillis(300);

  @RegisterExtension
  static WireMockExtension bank = WireMockExtension.newInstance()
      .options(wireMockConfig().dynamicPort())
      .build();

  private final AuthorizationRequest request = authorizationRequest();
  private AcquiringBankClient client;

  @BeforeEach
  void setUp() {
    client = client(bank.baseUrl());
  }

  @Test
  void authorize_sendsBankContractAndReadsAuthorization() {
    bank.stubFor(post(PAYMENTS).willReturn(okJson("""
        {"authorized": true, "authorization_code": "%s"}""".formatted(AUTHORIZATION_CODE))));

    AuthorizationResult result = client.authorize(request);

    assertTrue(result.authorized());
    assertEquals(AUTHORIZATION_CODE, result.authorizationCode());
    bank.verify(postRequestedFor(urlEqualTo(PAYMENTS)).withRequestBody(equalToJson("""
        {
          "card_number": "%s",
          "expiry_date": "04/2030",
          "currency": "GBP",
          "amount": 1050,
          "cvv": "123"
        }""".formatted(AUTHORIZED_CARD))));
  }

  @Test
  void authorize_readsDecline() {
    bank.stubFor(post(PAYMENTS).willReturn(okJson("""
        {"authorized": false, "authorization_code": ""}""")));

    assertFalse(client.authorize(request).authorized());
  }

  @Test
  void authorize_treatsServiceUnavailableAsUnavailableWithoutKeepingBody() {
    bank.stubFor(post(PAYMENTS).willReturn(serviceUnavailable()
        .withBody("{\"error_message\": \"card " + AUTHORIZED_CARD + " unavailable\"}")));

    BankUnavailableException thrown = assertAuthorizeFails(BankUnavailableException.class);

    assertEquals("Bank returned 503 SERVICE_UNAVAILABLE", thrown.getMessage());
    assertNull(thrown.getCause());
  }

  @Test
  void authorize_treatsOtherServerErrorAsOutcomeUnknown() {
    bank.stubFor(post(PAYMENTS).willReturn(aResponse().withStatus(500)));

    BankOutcomeUnknownException thrown = assertAuthorizeFails(BankOutcomeUnknownException.class);

    assertEquals("Bank returned 500 INTERNAL_SERVER_ERROR", thrown.getMessage());
  }

  @Test
  void authorize_treatsRefusedConnectionAsUnavailable() throws IOException {
    client = client("http://localhost:" + unusedPort());

    assertAuthorizeFails(BankUnavailableException.class);
  }

  @Test
  void authorize_treatsReadTimeoutAsOutcomeUnknown() {
    bank.stubFor(post(PAYMENTS).willReturn(okJson("{\"authorized\": true}")
        .withFixedDelay((int) READ_TIMEOUT.multipliedBy(3).toMillis())));

    BankOutcomeUnknownException thrown = assertAuthorizeFails(BankOutcomeUnknownException.class);

    assertNotNull(thrown.getCause(), "a failure without an answer keeps its cause for debugging");
  }

  @Test
  void authorize_treatsEmptySuccessAsOutcomeUnknown() {
    bank.stubFor(post(PAYMENTS).willReturn(aResponse().withStatus(200)));

    BankOutcomeUnknownException thrown = assertAuthorizeFails(BankOutcomeUnknownException.class);

    assertEquals("Bank returned an empty response", thrown.getMessage());
  }

  @ParameterizedTest(name = "bank answers {0}")
  @ValueSource(strings = {"{}", "{\"authorized\": null}"})
  void authorize_treatsMissingDecisionAsOutcomeUnknown(String body) {
    bank.stubFor(post(PAYMENTS).willReturn(okJson(body)));

    BankOutcomeUnknownException thrown = assertAuthorizeFails(BankOutcomeUnknownException.class);

    assertEquals("Bank returned no decision", thrown.getMessage());
  }

  @Test
  void authorize_treatsUnreadableAnswerAsOutcomeUnknownWithoutKeepingBody() {
    bank.stubFor(post(PAYMENTS).willReturn(okJson("{\"authorized\": \"" + AUTHORIZED_CARD + "\"}")));

    BankOutcomeUnknownException thrown = assertAuthorizeFails(BankOutcomeUnknownException.class);

    assertEquals("Bank answer could not be read", thrown.getMessage());
    assertNull(thrown.getCause());
  }

  @Test
  void authorize_treatsBadRequestAsIntegrationErrorWithoutKeepingBody() {
    bank.stubFor(post(PAYMENTS).willReturn(aResponse().withStatus(400)
        .withBody("{\"error_message\": \"card_number " + AUTHORIZED_CARD + " is invalid\"}")));

    BankIntegrationException thrown = assertAuthorizeFails(BankIntegrationException.class);

    assertEquals("Bank rejected the request with 400 BAD_REQUEST", thrown.getMessage());
    assertNull(thrown.getCause());
  }

  private <T extends BankException> T assertAuthorizeFails(Class<T> type) {
    return assertThrows(type, () -> client.authorize(request));
  }

  private static AcquiringBankClient client(String baseUrl) {
    BankProperties properties = new BankProperties(URI.create(baseUrl), Duration.ofSeconds(1),
        READ_TIMEOUT);
    RestClient restClient = new RestClientConfig().bankRestClient(RestClient.builder(), properties);
    return new HttpAcquiringBankClient(restClient);
  }

  private static int unusedPort() throws IOException {
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }
}
