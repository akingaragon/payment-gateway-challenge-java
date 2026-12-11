package com.checkout.payment.gateway.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

  @Bean
  public OpenAPI paymentGatewayOpenApi() {
    return new OpenAPI().info(new Info()
        .title("Payment Gateway API")
        .version("v1")
        .description("Lets merchants process card payments through an acquiring bank and "
            + "retrieve processed payments. Amounts are in minor currency units. Errors use "
            + "RFC 9457 problem details."));
  }

  /**
   * Builds the documented schemas with the application's own ObjectMapper, so the docs show the
   * snake_case names the API actually uses.
   */
  @Bean
  public ModelResolver modelResolver(ObjectMapper objectMapper) {
    return new ModelResolver(objectMapper);
  }
}
