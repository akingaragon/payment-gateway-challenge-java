package com.checkout.payment.gateway.client.bank;

import com.checkout.payment.gateway.domain.AuthorizationRequest;
import com.checkout.payment.gateway.domain.AuthorizationResult;
import com.checkout.payment.gateway.exception.business.BankIntegrationException;
import com.checkout.payment.gateway.exception.business.BankUnavailableException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Calls the acquiring bank over HTTP. The bank's JSON format ({@link BankPaymentRequest},
 * {@link BankPaymentResponse}) is mapped to and from domain types here and goes no further.
 *
 * <p>When the bank answered with an error status, the Spring exception is not kept as the cause:
 * its message holds the bank's error body, which may echo card data. Failures without an answer,
 * such as a timeout, keep their cause for debugging.
 *
 * <p>The client never retries: an authorization is not idempotent.
 */
@Component
public class HttpAcquiringBankClient implements AcquiringBankClient {

  private static final String PAYMENTS_PATH = "/payments";

  private final RestClient bankRestClient;

  public HttpAcquiringBankClient(RestClient bankRestClient) {
    this.bankRestClient = bankRestClient;
  }

  @Override
  public AuthorizationResult authorize(AuthorizationRequest request) {
    BankPaymentResponse response;
    try {
      response = bankRestClient.post()
          .uri(PAYMENTS_PATH)
          .body(BankPaymentRequest.from(request))
          .retrieve()
          .body(BankPaymentResponse.class);
    } catch (HttpClientErrorException e) {
      throw new BankIntegrationException("Bank rejected the request with " + e.getStatusCode(), null);
    } catch (HttpStatusCodeException e) {
      throw new BankUnavailableException("Bank returned " + e.getStatusCode(), null);
    } catch (RestClientException e) {
      throw new BankUnavailableException("Bank call failed: " + e.getClass().getSimpleName(), e);
    }
    if (response == null) {
      throw new BankUnavailableException("Bank returned an empty response", null);
    }
    if (response.authorized() == null) {
      throw new BankUnavailableException("Bank returned no decision", null);
    }
    return new AuthorizationResult(response.authorized(), response.authorizationCode());
  }
}
