package com.paylink.fraud.infrastructure.memory;

import com.paylink.common.Money;
import com.paylink.fraud.application.PaymentActivity;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps payment rows in a list. For unit tests: it is not a Spring bean.
 */
public class InMemoryPaymentActivity implements PaymentActivity {

    private static final Set<String> COUNTED = Set.of("FUNDS_HELD", "SENT_TO_BILLER", "UNKNOWN", "COMPLETED");

    /** One payment as the rules see it. */
    public record Row(UUID paymentId, UUID accountId, Money billAmount, String status, Instant createdAt) {
    }

    private final List<Row> rows = new ArrayList<>();

    public void add(UUID accountId, Money billAmount, String status, Instant createdAt) {
        rows.add(new Row(UUID.randomUUID(), accountId, billAmount, status, createdAt));
    }

    @Override
    public Money countedAmount(UUID accountId, Instant from, Instant to, UUID excludePaymentId) {
        Money total = Money.ZERO;
        for (Row row : rows) {
            boolean inRange = !row.createdAt().isBefore(from) && row.createdAt().isBefore(to);
            if (row.accountId().equals(accountId) && inRange && !row.paymentId().equals(excludePaymentId)
                    && COUNTED.contains(row.status())) {
                total = total.add(row.billAmount());
            }
        }
        return total;
    }

    @Override
    public int paymentsStartedSince(UUID accountId, Instant since, UUID excludePaymentId) {
        int count = 0;
        for (Row row : rows) {
            if (row.accountId().equals(accountId) && !row.createdAt().isBefore(since)
                    && !row.paymentId().equals(excludePaymentId)) {
                count++;
            }
        }
        return count;
    }
}
