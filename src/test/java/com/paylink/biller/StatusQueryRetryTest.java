package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.StatusQueryRetry;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StatusQueryRetryTest {

    @Test
    void executeStoresOutcomeAndTime() {
        BillerAdapter stub = new BillerAdapter() {
            @Override
            public InquiryResult inquiry(Map<String, String> customerInput) {
                throw new UnsupportedOperationException();
            }

            @Override
            public PaymentResult pay(BillerRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public PaymentResult queryStatus(String billerReference) {
                return PaymentResult.confirmed(billerReference);
            }
        };

        StatusQueryRetry retry = new StatusQueryRetry(stub, "BILLER-1", 1, Instant.now());
        retry.execute();

        assertEquals("CONFIRMED", retry.result());
        assertNotNull(retry.executedAt());
    }
}