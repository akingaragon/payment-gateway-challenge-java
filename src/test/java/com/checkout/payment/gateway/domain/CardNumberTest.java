package com.checkout.payment.gateway.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardNumberTest {

  @ParameterizedTest(name = "{0} -> {1}")
  @CsvSource({
      "2222405343248877, 8877",
      "22224053432400042, 0042" // leading zeros are kept
  })
  void lastFour_returnsLastFourDigits(String cardNumber, String expected) {
    assertEquals(expected, CardNumber.lastFour(cardNumber));
  }

  @Test
  void lastFour_rejectsTooShortInput() {
    assertThrows(IllegalArgumentException.class, () -> CardNumber.lastFour("123"));
  }

  @ParameterizedTest(name = "{0} -> {1}")
  @CsvSource(value = {
      "2222405343248877, ************8877",
      "123, ***", // too short: hidden completely
      "NULL, NULL"
  }, nullValues = "NULL")
  void mask_hidesAllButLastFourDigits(String cardNumber, String expected) {
    assertEquals(expected, CardNumber.mask(cardNumber));
  }
}
