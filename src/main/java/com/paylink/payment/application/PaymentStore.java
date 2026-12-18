package com.paylink.payment.application;

import com.paylink.payment.api.RefundStatus;
import com.paylink.payment.domain.BillInquiry;
import com.paylink.payment.domain.IdempotencyRecord;
import com.paylink.payment.domain.Payment;
import com.paylink.payment.domain.PaymentTransition;
import com.paylink.payment.domain.RefundRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Storage of Payment Processing (tables payment, payment_transition, bill_inquiry, idempotency_record and
 * refund_request). The database version is the owner of these tables (ADR 0003).
 */
public interface PaymentStore {

    /** Runs the work in one database transaction, so a state change and its ledger and audit rows are saved together. */
    <T> T inTransaction(Supplier<T> work);

    Payment insertPayment(Payment payment);

    Optional<Payment> findPayment(UUID paymentId);

    /** Reads the payment row with a lock, so two callbacks cannot change the same payment at the same time. */
    Optional<Payment> lockPayment(UUID paymentId);

    Optional<Payment> findPaymentByReference(String reference);

    /** The payment a biller reference belongs to, newest first. A callback is matched with this reference. */
    Optional<Payment> findPaymentByBillerReference(String billerReference);

    List<Payment> listPaymentsOfAccount(UUID accountId, int page, int size);

    Payment updatePayment(Payment payment);

    PaymentTransition insertTransition(PaymentTransition transition);

    List<PaymentTransition> transitionsOf(UUID paymentId);

    BillInquiry insertInquiry(BillInquiry inquiry);

    Optional<BillInquiry> findInquiryByReference(String inquiryReference);

    Optional<IdempotencyRecord> findIdempotency(UUID accountId, String idempotencyKey);

    /** Saves the key unless this customer already used it. Returns false when the key already exists (FR-10). */
    boolean insertIdempotencyIfAbsent(IdempotencyRecord record);

    RefundRequest insertRefundRequest(RefundRequest request);

    Optional<RefundRequest> findRefundRequest(long requestId);

    /**
     * The same row, locked for the rest of the transaction (SELECT ... FOR UPDATE). Two staff who approve the same
     * request at the same moment must not both credit the wallet.
     */
    Optional<RefundRequest> lockRefundRequest(long requestId);

    Optional<RefundRequest> findOpenRefundOf(UUID paymentId);

    RefundRequest updateRefundRequest(RefundRequest request);

    List<RefundRequest> listRefundRequests(RefundStatus status);
}
