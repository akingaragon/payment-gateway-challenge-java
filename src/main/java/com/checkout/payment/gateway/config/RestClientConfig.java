package com.checkout.payment.gateway.config;

import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

  /**
   * Builds the bank client from Spring Boot's {@link RestClient.Builder}, which records the
   * {@code http.client.requests} metric and propagates the trace context to the bank.
   */
  @Bean
  public RestClient bankRestClient(RestClient.Builder builder, BankProperties properties) {
    HttpClient httpClient = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(properties.connectTimeout())
        .build();
    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(properties.readTimeout());

    return builder
        .baseUrl(properties.baseUrl().toString())
        .requestFactory(requestFactory)
        .build();
  }
}
