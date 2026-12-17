package com.paylink.hardcases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * Hard case 3: when the biller refuses a payment, it fails and the hold is
 * released back to the customer's wallet.
 */
class HardCase3BillerRefusalTest extends AbstractIntegrationTest {

    @Test
    void billerRefusalReleasesHoldBackToWallet() {
        AccountView sara = createCustomerWithBalance("1000.00");
        BillerServiceView electricity = createElectricityService();
        InquiryView inquiry = inquireElectricity(sara.id(), electricity.id(), "12345679");

        ResponseEntity<PaymentView> response = pay(
                sara.id(), inquiry.inquiryReference(), "hc3-" + UUID.randomUUID());

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().status() == PaymentStatus.REFUNDED
                || response.getBody().status() == PaymentStatus.FAILED);

        WalletBalance balance = getBalance(sara.walletId());
        assertEquals(Money.of("1000.00"), balance.available());
        assertEquals(Money.ZERO, balance.held());
    }
}
