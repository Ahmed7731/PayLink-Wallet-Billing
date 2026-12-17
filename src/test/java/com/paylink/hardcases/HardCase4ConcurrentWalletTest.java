package com.paylink.hardcases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.integration.AbstractIntegrationTest;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.web.PaymentController;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Hard case 4: two concurrent payments from the same wallet when the balance
 * covers only one. Exactly one completes and the balance never goes negative.
 */
class HardCase4ConcurrentWalletTest extends AbstractIntegrationTest {

    @Test
    void concurrentPaymentsNeverOverdrawTheWallet() throws Exception {
        AccountView sara = createCustomerWithBalance("500.00");
        BillerServiceView electricity = createElectricityService();
        InquiryView firstInquiry = inquireElectricity(sara.id(), electricity.id(), "12345671");
        InquiryView secondInquiry = inquireElectricity(sara.id(), electricity.id(), "12345672");

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<ResponseEntity<String>> f1 = pool.submit(
                    () -> sendPaymentAfterLatch(start, sara.id(), firstInquiry.inquiryReference()));
            Future<ResponseEntity<String>> f2 = pool.submit(
                    () -> sendPaymentAfterLatch(start, sara.id(), secondInquiry.inquiryReference()));
            start.countDown();

            ResponseEntity<String> r1 = f1.get();
            ResponseEntity<String> r2 = f2.get();

            int completed = countCompleted(r1) + countCompleted(r2);
            int rejected = countRejected(r1) + countRejected(r2);
            assertEquals(1, completed);
            assertEquals(1, rejected);
        } finally {
            pool.shutdownNow();
        }

        WalletBalance balance = getBalance(sara.walletId());
        assertFalse(balance.available().isNegative());
        assertEquals(Money.of("147.50"), balance.available());
        assertEquals(Money.ZERO, balance.held());
    }

    private ResponseEntity<String> sendPaymentAfterLatch(
            CountDownLatch start, UUID accountId, String inquiryRef) throws InterruptedException {
        start.await();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Idempotency-Key", "hc4-" + UUID.randomUUID());
        headers.set("X-Actor", "sara");
        PaymentController.PayRequest body = new PaymentController.PayRequest(accountId, null, inquiryRef);
        return rest.exchange(
                "/api/payments", HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }

    private static int countCompleted(ResponseEntity<String> response) {
        String body = response.getBody();
        if (response.getStatusCode().is2xxSuccessful() && body != null && body.contains("\"COMPLETED\"")) {
            return 1;
        }
        return 0;
    }

    private static int countRejected(ResponseEntity<String> response) {
        String body = response.getBody();
        if (response.getStatusCode().is4xxClientError()) {
            return 1;
        }
        if (response.getStatusCode().is2xxSuccessful() && body != null && body.contains("\"REJECTED\"")) {
            return 1;
        }
        return 0;
    }
}
