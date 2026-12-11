package com.checkout.payment.gateway.client.bank;

import com.checkout.payment.gateway.domain.AuthorizationRequest;
import com.checkout.payment.gateway.domain.AuthorizationResult;

/**
 * The gateway's port to the acquiring bank. It speaks domain types, so the bank's wire format
 * stays inside the adapter, and a second acquirer would be a second adapter.
 */
public interface AcquiringBankClient {

  AuthorizationResult authorize(AuthorizationRequest request);
}
