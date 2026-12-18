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
 * Hard case 2: when the biller does not answer within timeout, the payment
 * becomes UNKNOWN and the money stays held.
 */
class HardCase2BillerTimeoutTest extends AbstractIntegrationTest {

    @Test
    void billerTimeoutLeavesPaymentUnknownWithFundsHeld() {
        AccountView sara = createCustomerWithBalance("1000.00");
        BillerServiceView electricity = createElectricityService();
        InquiryView inquiry = inquireElectricity(sara.id(), electricity.id(), "12345678");

        ResponseEntity<PaymentView> response = pay(
                sara.id(), inquiry.inquiryReference(), "hc2-" + UUID.randomUUID());

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(PaymentStatus.UNKNOWN, response.getBody().status());

        WalletBalance balance = getBalance(sara.walletId());
        assertEquals(Money.of("647.50"), balance.available());
        assertEquals(Money.of("352.50"), balance.held());
    }
}
