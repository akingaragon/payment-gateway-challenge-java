package com.checkout.payment.gateway.client.bank;

import com.checkout.payment.gateway.domain.AuthorizationRequest;
import com.checkout.payment.gateway.domain.AuthorizationResult;
import com.checkout.payment.gateway.exception.business.BankIntegrationException;
import com.checkout.payment.gateway.exception.business.BankOutcomeUnknownException;
import com.checkout.payment.gateway.exception.business.BankUnavailableException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Calls the acquiring bank over HTTP. The bank's JSON format ({@link BankPaymentRequest},
 * {@link BankPaymentResponse}) is mapped to and from domain types here and goes no further.
 *
 * <p>A failure is "unavailable" only when the bank certainly did not process the payment: it
 * answered 503, or the connection could not be opened. Any other failure without a usable decision,
 * such as a read timeout or an unreadable answer, means the outcome is unknown.
 *
 * <p>When the bank answered, the Spring exception is not kept as the cause: its message can hold
 * the bank's body, which may echo card data. Failures without an answer keep their cause for
 * debugging.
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
      String message = "Bank returned " + e.getStatusCode();
      if (e.getStatusCode().isSameCodeAs(HttpStatus.SERVICE_UNAVAILABLE)) {
        throw new BankUnavailableException(message, null);
      }
      throw new BankOutcomeUnknownException(message, null);
    } catch (ResourceAccessException e) {
      if (neverReachedBank(e)) {
        throw new BankUnavailableException("Bank unreachable: " + rootCauseName(e), e);
      }
      throw new BankOutcomeUnknownException("No answer from the bank: " + rootCauseName(e), e);
    } catch (RestClientException e) {
      throw new BankOutcomeUnknownException("Bank answer could not be read", null);
    }
    if (response == null) {
      throw new BankOutcomeUnknownException("Bank returned an empty response", null);
    }
    if (response.authorized() == null) {
      throw new BankOutcomeUnknownException("Bank returned no decision", null);
    }
    return new AuthorizationResult(response.authorized(), response.authorizationCode());
  }

  /**
   * Whether the connection could not be opened, so the payment never reached the bank.
   */
  private static boolean neverReachedBank(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof ConnectException || cause instanceof HttpConnectTimeoutException
          || cause instanceof UnknownHostException) {
        return true;
      }
    }
    return false;
  }

  private static String rootCauseName(Throwable failure) {
    Throwable root = failure;
    while (root.getCause() != null) {
      root = root.getCause();
    }
    return root.getClass().getSimpleName();
  }
}
