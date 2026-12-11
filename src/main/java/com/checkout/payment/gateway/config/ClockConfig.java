package com.checkout.payment.gateway.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

  /**
   * A single source of "now", in UTC, so card expiry checks and timestamps can be pinned in tests.
   */
  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }
}
