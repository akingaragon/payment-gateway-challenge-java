package com.checkout.payment.gateway.domain;

import static com.checkout.payment.gateway.util.TestDataHelper.AUTHORIZED_CARD;
import static com.checkout.payment.gateway.util.TestDataHelper.CVV;
import static com.checkout.payment.gateway.util.TestDataHelper.authorizationRequest;
import static com.checkout.payment.gateway.util.TestDataHelper.validRequest;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.checkout.payment.gateway.client.bank.BankPaymentRequest;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The objects that hold the full card number and CVV must not reveal them when logged by accident.
 */
class CardDataToStringTest {

  @ParameterizedTest(name = "{0}")
  @MethodSource("cardHolders")
  void toString_masksCardNumberAndCvv(Object cardHolder) {
    String text = cardHolder.toString();

    assertFalse(text.contains(AUTHORIZED_CARD), "full card number leaked: " + text);
    assertTrue(text.contains("cardNumber=************8877"), text);
    assertFalse(text.contains("cvv=" + CVV), "CVV leaked: " + text);
    assertTrue(text.contains("cvv=***"), text);
  }

  static Stream<Arguments> cardHolders() {
    return Stream.of(
        arguments(named("PostPaymentRequest", validRequest())),
        arguments(named("AuthorizationRequest", authorizationRequest())),
        arguments(named("BankPaymentRequest", BankPaymentRequest.from(authorizationRequest()))));
  }
}
