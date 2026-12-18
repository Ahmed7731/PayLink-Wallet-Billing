package com.paylink.payment.infrastructure.memory;

import com.paylink.payment.api.RefundStatus;
import com.paylink.payment.application.PaymentStore;
import com.paylink.payment.domain.BillInquiry;
import com.paylink.payment.domain.IdempotencyRecord;
import com.paylink.payment.domain.Payment;
import com.paylink.payment.domain.PaymentTransition;
import com.paylink.payment.domain.RefundRequest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Keeps payments in memory. For unit tests: it is not a Spring bean.
 *
 * It behaves like the database where the rules depend on it: an idempotency key can be used once per account, the
 * transitions of a payment are kept in order, and a transaction is one lock.
 */
public class InMemoryPaymentStore implements PaymentStore {

    private final Map<UUID, Payment> payments = new ConcurrentHashMap<>();
    private final Map<String, UUID> paymentsByReference = new ConcurrentHashMap<>();
    private final Map<String, List<UUID>> paymentsByBillerReference = new ConcurrentHashMap<>();
    private final Map<UUID, List<PaymentTransition>> transitions = new ConcurrentHashMap<>();
    private final Map<String, BillInquiry> inquiries = new ConcurrentHashMap<>();
    private final Map<String, IdempotencyRecord> idempotency = new ConcurrentHashMap<>();
    private final Map<Long, RefundRequest> refunds = new ConcurrentHashMap<>();
    private final AtomicLong transitionIds = new AtomicLong(1);
    private final AtomicLong inquiryIds = new AtomicLong(1);
    private final AtomicLong refundIds = new AtomicLong(1);
    private final ReentrantLock lock = new ReentrantLock();

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Payment insertPayment(Payment payment) {
        payments.put(payment.id(), payment);
        paymentsByReference.put(payment.reference(), payment.id());
        return payment;
    }

    @Override
    public Optional<Payment> findPayment(UUID paymentId) {
        return Optional.ofNullable(payments.get(paymentId));
    }

    @Override
    public Optional<Payment> lockPayment(UUID paymentId) {
        return findPayment(paymentId);
    }

    @Override
    public Optional<Payment> findPaymentByReference(String reference) {
        return Optional.ofNullable(paymentsByReference.get(reference)).flatMap(this::findPayment);
    }

    @Override
    public Optional<Payment> findPaymentByBillerReference(String billerReference) {
        List<UUID> ids = paymentsByBillerReference.getOrDefault(billerReference, List.of());
        if (ids.isEmpty()) {
            return Optional.empty();
        }
        return findPayment(ids.get(ids.size() - 1));
    }

    @Override
    public List<Payment> listPaymentsOfAccount(UUID accountId, int page, int size) {
        return payments.values().stream()
                .filter(p -> p.accountId().equals(accountId))
                .sorted(Comparator.comparing(Payment::createdAt).reversed())
                .skip((long) page * size).limit(size).toList();
    }

    @Override
    public Payment updatePayment(Payment payment) {
        payments.put(payment.id(), payment);
        if (payment.billerReference() != null) {
            List<UUID> ids = paymentsByBillerReference.computeIfAbsent(payment.billerReference(),
                    key -> new ArrayList<>());
            if (!ids.contains(payment.id())) {
                ids.add(payment.id());
            }
        }
        return payment;
    }

    @Override
    public PaymentTransition insertTransition(PaymentTransition transition) {
        PaymentTransition saved = new PaymentTransition(transitionIds.getAndIncrement(), transition.paymentId(),
                transition.fromStatus(), transition.toStatus(), transition.reason(), transition.createdAt());
        transitions.computeIfAbsent(transition.paymentId(), key -> new ArrayList<>()).add(saved);
        return saved;
    }

    @Override
    public List<PaymentTransition> transitionsOf(UUID paymentId) {
        return List.copyOf(transitions.getOrDefault(paymentId, List.of()));
    }

    @Override
    public BillInquiry insertInquiry(BillInquiry inquiry) {
        BillInquiry saved = new BillInquiry(inquiryIds.getAndIncrement(), inquiry.inquiryReference(),
                inquiry.accountId(), inquiry.billerServiceId(), inquiry.inputValues(), inquiry.billAmount(),
                inquiry.feeAmount(), inquiry.totalAmount(), inquiry.createdAt(), inquiry.expiresAt());
        inquiries.put(saved.inquiryReference(), saved);
        return saved;
    }

    @Override
    public Optional<BillInquiry> findInquiryByReference(String inquiryReference) {
        return Optional.ofNullable(inquiries.get(inquiryReference));
    }

    @Override
    public Optional<IdempotencyRecord> findIdempotency(UUID accountId, String idempotencyKey) {
        return Optional.ofNullable(idempotency.get(accountId + "|" + idempotencyKey));
    }

    @Override
    public boolean insertIdempotencyIfAbsent(IdempotencyRecord record) {
        String key = record.accountId() + "|" + record.idempotencyKey();
        return idempotency.putIfAbsent(key, record) == null;
    }

    @Override
    public RefundRequest insertRefundRequest(RefundRequest request) {
        RefundRequest saved = new RefundRequest(refundIds.getAndIncrement(), request.paymentId(),
                request.requestedBy(), request.status(), request.reason(), request.decisionReason(),
                request.requestedAt(), request.decidedAt());
        refunds.put(saved.id(), saved);
        return saved;
    }

    @Override
    public Optional<RefundRequest> findRefundRequest(long requestId) {
        return Optional.ofNullable(refunds.get(requestId));
    }

    @Override
    public Optional<RefundRequest> lockRefundRequest(long requestId) {
        return findRefundRequest(requestId);
    }

    @Override
    public Optional<RefundRequest> findOpenRefundOf(UUID paymentId) {
        return refunds.values().stream()
                .filter(r -> r.paymentId().equals(paymentId))
                .filter(r -> r.status() != RefundStatus.DECLINED)
                .findFirst();
    }

    @Override
    public RefundRequest updateRefundRequest(RefundRequest request) {
        refunds.put(request.id(), request);
        return request;
    }

    @Override
    public List<RefundRequest> listRefundRequests(RefundStatus status) {
        return refunds.values().stream()
                .filter(r -> status == null || r.status() == status)
                .sorted(Comparator.comparingLong(RefundRequest::id)).toList();
    }
}
