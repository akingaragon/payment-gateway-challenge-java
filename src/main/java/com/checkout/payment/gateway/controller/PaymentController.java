package com.checkout.payment.gateway.controller;

import com.checkout.payment.gateway.dto.request.PostPaymentRequest;
import com.checkout.payment.gateway.dto.response.PaymentResponse;
import com.checkout.payment.gateway.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments")
public class PaymentController {

  private final PaymentService paymentService;

  public PaymentController(PaymentService paymentService) {
    this.paymentService = paymentService;
  }

  // Error responses use an empty @Content: without it, springdoc documents them with the
  // PaymentResponse schema. Their real shape is shown in the README.
  @PostMapping
  @Operation(
      summary = "Process a card payment",
      description = "Validates the payment, sends it to the acquiring bank and returns the "
          + "bank's decision.")
  @ApiResponse(
      responseCode = "201",
      description = "Processed: status is Authorized or Declined")
  @ApiResponse(
      responseCode = "400",
      description = "Rejected: the request is invalid",
      content = @Content)
  @ApiResponse(
      responseCode = "502",
      description = "The acquiring bank is unavailable or failed, or the outcome is unknown",
      content = @Content)
  public ResponseEntity<PaymentResponse> processPayment(@Valid @RequestBody PostPaymentRequest request) {
    PaymentResponse payment = paymentService.processPayment(request);
    URI location = ServletUriComponentsBuilder.fromCurrentRequest()
        .path("/{id}")
        .buildAndExpand(payment.id())
        .toUri();
    return ResponseEntity.created(location).body(payment);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Retrieve a processed payment")
  @ApiResponse(responseCode = "200", description = "The payment")
  @ApiResponse(responseCode = "404", description = "No payment with this id",
      content = @Content)
  public PaymentResponse getPayment(@PathVariable UUID id) {
    return paymentService.getPayment(id);
  }
}
