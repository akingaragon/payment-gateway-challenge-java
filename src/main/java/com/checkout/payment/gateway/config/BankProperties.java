package com.checkout.payment.gateway.config;

import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Connection settings for the acquiring bank. Validated at startup, so a missing URL stops the
 * application instead of failing the first payment.
 */
@Validated
@ConfigurationProperties(prefix = "gateway.bank")
public record BankProperties(
    @NotNull URI baseUrl,
    @NotNull Duration connectTimeout,
    @NotNull Duration readTimeout) {

}
