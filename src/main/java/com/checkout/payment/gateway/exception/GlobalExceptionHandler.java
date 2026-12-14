package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.dto.response.RejectionError;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.business.BankIntegrationException;
import com.checkout.payment.gateway.exception.business.BankOutcomeUnknownException;
import com.checkout.payment.gateway.exception.business.BankUnavailableException;
import com.checkout.payment.gateway.exception.business.PaymentNotFoundException;
import com.checkout.payment.gateway.service.PaymentMetrics;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps every failure to an RFC 9457 problem response. Rejected payments carry the full list of
 * invalid fields, keyed by the JSON names the merchant sent. Rejected values are never echoed or
 * logged, because they can contain card data. The gateway's own problems carry a {@code type} such
 * as {@code /problems/bank-unavailable}, which clients can branch on; Spring's generic errors keep
 * the RFC default {@code about:blank}, as their HTTP status says it all.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
  private static final PropertyNamingStrategies.SnakeCaseStrategy SNAKE_CASE = new PropertyNamingStrategies.SnakeCaseStrategy();
  private static final String PROBLEM_TYPE_BASE = "/problems/";

  private final PaymentMetrics paymentMetrics;

  public GlobalExceptionHandler(PaymentMetrics paymentMetrics) {
    this.paymentMetrics = paymentMetrics;
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<RejectionError> errors = ex.getBindingResult().getFieldErrors().stream()
        .map(error -> new RejectionError(SNAKE_CASE.translate(error.getField()),
            error.getDefaultMessage()))
        .sorted(Comparator.comparing(RejectionError::field)
            .thenComparing(RejectionError::message))
        .toList();
    return rejected(errors);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return rejected(List.of(unreadableBodyError(ex)));
  }

  @ExceptionHandler(PaymentNotFoundException.class)
  public ResponseEntity<ProblemDetail> handlePaymentNotFound(PaymentNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "payment-not-found", "Payment not found",
        ex.getMessage());
  }

  @ExceptionHandler(BankUnavailableException.class)
  public ResponseEntity<ProblemDetail> handleBankUnavailable(BankUnavailableException ex) {
    log.warn("Acquiring bank unavailable: {}", ex.getMessage());
    return problem(HttpStatus.BAD_GATEWAY, "bank-unavailable", "Acquiring bank unavailable",
        "The payment was not processed because the acquiring bank is unavailable. It is safe to "
            + "retry.");
  }

  @ExceptionHandler(BankOutcomeUnknownException.class)
  public ResponseEntity<ProblemDetail> handleBankOutcomeUnknown(BankOutcomeUnknownException ex) {
    log.warn("Payment outcome unknown: {}", ex.getMessage());
    return problem(HttpStatus.BAD_GATEWAY, "bank-outcome-unknown", "Payment outcome unknown",
        "The acquiring bank did not return a usable decision. The payment may still have been "
            + "authorized, so do not retry it automatically.");
  }

  @ExceptionHandler(BankIntegrationException.class)
  public ResponseEntity<ProblemDetail> handleBankIntegration(BankIntegrationException ex) {
    log.error("Acquiring bank integration error", ex);
    return problem(HttpStatus.BAD_GATEWAY, "bank-error", "Acquiring bank error",
        "The payment was not processed.");
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
    log.error("Unexpected error", ex);
    return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-server-error", "Internal error",
        "An unexpected error occurred.");
  }

  private ResponseEntity<Object> rejected(List<RejectionError> errors) {
    paymentMetrics.paymentProcessed(PaymentStatus.REJECTED);
    // Field names only: the rejected values can contain card data.
    log.info("Payment rejected: fields={}", errors.stream().map(RejectionError::field).toList());
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
        "The payment request is invalid and was not sent to the bank.");
    problem.setType(problemType("payment-rejected"));
    problem.setTitle("Payment rejected");
    problem.setProperty("payment_status", PaymentStatus.REJECTED.getName());
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  private static RejectionError unreadableBodyError(HttpMessageNotReadableException ex) {
    if (ex.getCause() instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
      String field = mapping.getPath().stream()
          .map(JsonMappingException.Reference::getFieldName)
          .collect(Collectors.joining("."));
      return new RejectionError(field, "has an invalid type or format");
    }
    return new RejectionError("body", "must be a valid JSON payment request");
  }

  private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String type,
      String title, String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setType(problemType(type));
    problem.setTitle(title);
    return ResponseEntity.status(status).body(problem);
  }

  /**
   * A stable, machine-readable error type, so clients can branch without parsing the title.
   */
  private static URI problemType(String name) {
    return URI.create(PROBLEM_TYPE_BASE + name);
  }
}
