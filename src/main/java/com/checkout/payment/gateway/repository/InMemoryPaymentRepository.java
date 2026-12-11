package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.domain.Payment;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

/**
 * Test-double store, as the challenge allows. It is thread-safe, but unbounded and lost on restart,
 * so a real deployment replaces it with a database behind the same interface.
 */
@Repository
public class InMemoryPaymentRepository implements PaymentRepository {

  private final Map<UUID, Payment> payments = new ConcurrentHashMap<>();

  @Override
  public void save(Payment payment) {
    payments.put(payment.id(), payment);
  }

  @Override
  public Optional<Payment> findById(UUID id) {
    return Optional.ofNullable(payments.get(id));
  }
}
