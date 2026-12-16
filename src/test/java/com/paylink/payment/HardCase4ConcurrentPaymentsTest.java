package com.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.support.PaymentFixture;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Hard case 4 of the brief on the payment side: two payments of one wallet start at the same moment and the money
 * only covers one of them. Exactly one payment is Completed, the other is Rejected, and the available balance never
 * goes below zero (FR-12, FR-18).
 */
class HardCase4ConcurrentPaymentsTest {

    private PaymentFixture fixture;
    private AccountView sara;
    private BillerServiceView service;

    @BeforeEach
    void setUp() {
        fixture = new PaymentFixture();
        sara = fixture.customer("352.50");
        service = fixture.electricityService();
    }

    private String inquire() {
        InquiryView inquiry = fixture.payments.inquire(new InquiryCommand(sara.id(), service.id(),
                Map.of("meterNumber", "12345678"), Money.ZERO, "sara"));
        return inquiry.inquiryReference();
    }

    @Test
    void twoPaymentsThatOnlyOneWalletBalanceCoversCompleteOnceAndRejectOnce() throws Exception {
        String firstInquiry = inquire();
        String secondInquiry = inquire();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<PaymentView>> results = new ArrayList<>();
            for (String inquiry : List.of(firstInquiry, secondInquiry)) {
                results.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return fixture.payments.pay(new InitiatePaymentCommand(sara.id(), null, inquiry,
                            "key-" + inquiry, "sara"));
                }));
            }
            start.countDown();
            List<PaymentView> paid = new ArrayList<>();
            for (Future<PaymentView> result : results) {
                paid.add(result.get(10, TimeUnit.SECONDS));
            }

            long completed = paid.stream().filter(p -> p.status() == PaymentStatus.COMPLETED).count();
            long rejected = paid.stream().filter(p -> p.status() == PaymentStatus.REJECTED).count();
            assertEquals(1, completed, "exactly one payment must go through");
            assertEquals(1, rejected, "the other one must be rejected, not sent to the biller");
            assertEquals(Money.ZERO, fixture.available(sara), "the balance never goes below zero");
            assertEquals(Money.ZERO, fixture.held(sara));
            assertEquals(1, fixture.billers.payments, "the biller is called once");
            assertEquals(Money.of("2.50"), fixture.feeIncome());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twentyPaymentsOfOneWalletNeverMakeTheBalanceNegative() throws Exception {
        AccountView rich = fixture.customer("1000.00");
        List<String> inquiries = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            inquiries.add(fixture.payments.inquire(new InquiryCommand(rich.id(), service.id(),
                    Map.of("meterNumber", "12345678"), Money.ZERO, "sara")).inquiryReference());
        }
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<PaymentView>> results = new ArrayList<>();
            int index = 0;
            for (String inquiry : inquiries) {
                int number = index++;
                results.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return fixture.payments.pay(new InitiatePaymentCommand(rich.id(), null, inquiry,
                            "key-" + number, "sara"));
                }));
            }
            start.countDown();
            int completed = 0;
            int rejected = 0;
            for (Future<PaymentView> result : results) {
                PaymentStatus status = result.get(20, TimeUnit.SECONDS).status();
                if (status == PaymentStatus.COMPLETED) {
                    completed++;
                } else if (status == PaymentStatus.REJECTED) {
                    rejected++;
                }
            }

            assertEquals(20, completed + rejected, "every request ends in Completed or Rejected");
            assertEquals(2, completed, "1000.00 covers two payments of 352.50");
            assertEquals(18, rejected);
            assertTrue(!fixture.available(rich).isNegative(), "the balance never goes below zero");
            assertEquals(Money.of("295.00"), fixture.available(rich));
        } finally {
            pool.shutdownNow();
        }
    }
}
