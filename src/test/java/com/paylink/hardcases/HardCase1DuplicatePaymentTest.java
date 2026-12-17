package com.paylink.hardcases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.integration.AbstractIntegrationTest;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Hard case 1: sending the same payment request twice with the same idempotency
 * key charges the wallet once and returns the original payment.
 */
class HardCase1DuplicatePaymentTest extends AbstractIntegrationTest {

    @Test
    void duplicatePaymentRequestChargesWalletOnlyOnce() {
        AccountView sara = createCustomerWithBalance("1000.00");
        BillerServiceView electricity = createElectricityService();
        InquiryView inquiry = inquireElectricity(sara.id(), electricity.id(), "12345671");
        String idempotencyKey = "hc1-" + UUID.randomUUID();

        ResponseEntity<PaymentView> first = pay(sara.id(), inquiry.inquiryReference(), idempotencyKey);
        ResponseEntity<PaymentView> second = pay(sara.id(), inquiry.inquiryReference(), idempotencyKey);

        assertEquals(HttpStatus.CREATED, first.getStatusCode());
        assertEquals(HttpStatus.CREATED, second.getStatusCode());
        assertNotNull(first.getBody());
        assertNotNull(second.getBody());
        assertEquals(first.getBody().id(), second.getBody().id());
        assertEquals(PaymentStatus.COMPLETED, first.getBody().status());
        assertEquals(PaymentStatus.COMPLETED, second.getBody().status());

        WalletBalance balance = getBalance(sara.walletId());
        assertEquals(Money.of("647.50"), balance.available());
        assertEquals(Money.ZERO, balance.held());
    }
}
