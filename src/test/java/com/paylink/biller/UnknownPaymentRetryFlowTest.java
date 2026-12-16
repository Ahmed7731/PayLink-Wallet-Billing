package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.BillerSettings;
import com.paylink.biller.application.PaymentTimeoutService;
import com.paylink.biller.application.StatusQueryRetryRecorder;
import com.paylink.biller.payments.api.PaymentStateService;
import com.paylink.biller.payments.api.PaymentStatus;
import com.paylink.common.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UnknownPaymentRetryFlowTest {

    private static final class FakePaymentState implements PaymentStateService {
        private PaymentStatus status = PaymentStatus.FUNDS_HELD;
        private int captures;
        private int releases;

        @Override
        public PaymentStatus getStatus(UUID paymentId) {
            return status;
        }

        @Override
        public boolean isUnknown(UUID paymentId) {
            return status == PaymentStatus.UNKNOWN;
        }

        @Override
        public void markSentToBiller(UUID paymentId, String billerReference) {
            status = PaymentStatus.SENT_TO_BILLER;
        }

        @Override
        public void markUnknown(UUID paymentId, String billerReference, String reason) {
            status = PaymentStatus.UNKNOWN;
        }

        @Override
        public boolean applyBillerOutcome(
                UUID paymentId,
                BillerOutcome outcome,
                String billerReference,
                String reason) {
            if (outcome == BillerOutcome.CONFIRMED) {
                status = PaymentStatus.COMPLETED;
                captures++;
                return true;
            }
            if (outcome == BillerOutcome.REFUSED) {
                status = PaymentStatus.REFUNDED;
                releases++;
                return true;
            }
            return false;
        }
    }

    private static final class SequenceAdapter implements BillerAdapter {
        private final Deque<PaymentResult> payResults = new ArrayDeque<>();
        private final Deque<PaymentResult> statusResults = new ArrayDeque<>();
        private final List<String> queriedRefs = new ArrayList<>();

        @Override
        public InquiryResult inquiry(Map<String, String> customerInput) {
            throw new UnsupportedOperationException();
        }

        @Override
        public PaymentResult pay(BillerRequest request) {
            return payResults.removeFirst();
        }

        @Override
        public PaymentResult queryStatus(String billerReference) {
            queriedRefs.add(billerReference);
            return statusResults.removeFirst();
        }
    }

    private static final class RecordingRecorder implements StatusQueryRetryRecorder {
        private final List<String> attempts = new ArrayList<>();

        @Override
        public void record(
                UUID paymentId,
                int attemptNumber,
                Instant scheduledAt,
                Instant executedAt,
                String result) {
            attempts.add(attemptNumber + ":" + result);
        }
    }

    private static BillerSettings settingsWithDefaults() {
        return new BillerSettings(null) {
            @Override
            public List<Duration> retryDelays() {
                return List.of(
                        Duration.ofMinutes(1),
                        Duration.ofMinutes(5),
                        Duration.ofMinutes(15));
            }
        };
    }

    @Test
    void unknownOutcomeSchedulesThreeRetriesAt1_5_15Minutes() {
        FakePaymentState state = new FakePaymentState();
        ManualRetryScheduler scheduler = new ManualRetryScheduler();
        PaymentTimeoutService service = new PaymentTimeoutService(
                state, settingsWithDefaults(), scheduler, new RecordingRecorder());

        SequenceAdapter adapter = new SequenceAdapter();
        adapter.payResults.add(PaymentResult.unknown("REF-1"));

        UUID paymentId = UUID.randomUUID();
        Instant before = Instant.now();
        service.sendAndHandleTimeout(
                paymentId,
                adapter,
                new BillerRequest("PAY-1", "K-1", Money.of("100.00"), "BILL-1", null));

        assertEquals(PaymentStatus.UNKNOWN, state.getStatus(paymentId));
        assertEquals(0, state.captures);
        assertEquals(0, state.releases);
        assertEquals(3, scheduler.scheduled().size());

        assertTrue(scheduler.scheduled().get(0).runAt()
                .isAfter(before.plus(Duration.ofSeconds(55))));
        assertTrue(scheduler.scheduled().get(1).runAt()
                .isAfter(before.plus(Duration.ofMinutes(4))));
        assertTrue(scheduler.scheduled().get(2).runAt()
                .isAfter(before.plus(Duration.ofMinutes(14))));
    }

    @Test
    void requeryConfirmedCompletesOnceAndStopsRemainingRetries() {
        FakePaymentState state = new FakePaymentState();
        ManualRetryScheduler scheduler = new ManualRetryScheduler();
        RecordingRecorder recorder = new RecordingRecorder();
        PaymentTimeoutService service = new PaymentTimeoutService(
                state, settingsWithDefaults(), scheduler, recorder);

        SequenceAdapter adapter = new SequenceAdapter();
        adapter.payResults.add(PaymentResult.unknown("REF-1"));
        adapter.statusResults.add(PaymentResult.confirmed("REF-1"));

        UUID paymentId = UUID.randomUUID();
        service.sendAndHandleTimeout(
                paymentId,
                adapter,
                new BillerRequest("PAY-1", "K-1", Money.of("100.00"), "BILL-1", null));

        scheduler.scheduled().get(0).command().execute();
        assertEquals(PaymentStatus.COMPLETED, state.getStatus(paymentId));
        assertEquals(1, state.captures);

        scheduler.scheduled().get(1).command().execute();
        scheduler.scheduled().get(2).command().execute();

        assertEquals(1, state.captures);
        assertEquals(1, adapter.queriedRefs.size());
        assertEquals(List.of("1:CONFIRMED"), recorder.attempts);
    }

    @Test
    void requeryRefusedReleasesHoldOnceAndMovesToRefunded() {
        FakePaymentState state = new FakePaymentState();
        ManualRetryScheduler scheduler = new ManualRetryScheduler();
        PaymentTimeoutService service = new PaymentTimeoutService(
                state, settingsWithDefaults(), scheduler, new RecordingRecorder());

        SequenceAdapter adapter = new SequenceAdapter();
        adapter.payResults.add(PaymentResult.unknown("REF-2"));
        adapter.statusResults.add(PaymentResult.refused("REF-2", "ERR", "refused"));

        UUID paymentId = UUID.randomUUID();
        service.sendAndHandleTimeout(
                paymentId,
                adapter,
                new BillerRequest("PAY-2", "K-2", Money.of("100.00"), "BILL-2", null));

        scheduler.scheduled().get(0).command().execute();
        assertEquals(PaymentStatus.REFUNDED, state.getStatus(paymentId));
        assertEquals(1, state.releases);

        scheduler.scheduled().get(1).command().execute();
        scheduler.scheduled().get(2).command().execute();

        assertEquals(1, state.releases);
        assertEquals(1, adapter.queriedRefs.size());
    }

    @Test
    void threeInconclusiveRetriesLeavePaymentUnknownAndHoldRetained() {
        FakePaymentState state = new FakePaymentState();
        ManualRetryScheduler scheduler = new ManualRetryScheduler();
        PaymentTimeoutService service = new PaymentTimeoutService(
                state, settingsWithDefaults(), scheduler, new RecordingRecorder());

        SequenceAdapter adapter = new SequenceAdapter();
        adapter.payResults.add(PaymentResult.unknown("REF-3"));
        adapter.statusResults.add(PaymentResult.unknown("REF-3"));
        adapter.statusResults.add(PaymentResult.unknown("REF-3"));
        adapter.statusResults.add(PaymentResult.unknown("REF-3"));

        UUID paymentId = UUID.randomUUID();
        service.sendAndHandleTimeout(
                paymentId,
                adapter,
                new BillerRequest("PAY-3", "K-3", Money.of("100.00"), "BILL-3", null));

        for (ManualRetryScheduler.Scheduled scheduled : scheduler.scheduled()) {
            scheduled.command().execute();
        }

        assertEquals(PaymentStatus.UNKNOWN, state.getStatus(paymentId));
        assertEquals(0, state.captures);
        assertEquals(0, state.releases);
        assertEquals(3, adapter.queriedRefs.size());
    }
}