package com.paylink.payment.api;

import java.util.List;
import java.util.UUID;

/**
 * Public interface of Payment Processing (FR-8 to FR-14, FR-17, FR-27).
 *
 * The flow of one payment is the one of section 2.2 of the brief: the payment row is saved first, then the fraud
 * check and the hold run in one locked step, then the payment is sent to the biller, and finally the result is
 * applied. The biller is never called while a database transaction is open.
 */
public interface PaymentService {

    /** The bill, the fee and the total of one bill, without moving money (FR-8). */
    InquiryView inquire(InquiryCommand command);

    InquiryView getInquiry(String inquiryReference);

    /** Pays a bill from the wallet (FR-9). The same idempotency key always returns the same payment (FR-10). */
    PaymentView pay(InitiatePaymentCommand command);

    PaymentView getPayment(UUID paymentId);

    PaymentView getPaymentByReference(String reference);

    List<PaymentView> listPaymentsOfAccount(UUID accountId, int page, int size);

    /** Every state change of one payment, oldest first (FR-11). */
    List<PaymentTransitionView> history(UUID paymentId);

    /** Asks the biller again about an Unknown payment with the original biller reference (FR-13). */
    PaymentView queryStatus(UUID paymentId, String actor);

    /** Applies a late answer of a biller. A duplicate or contradicting callback changes no money (FR-14). */
    PaymentView applyCallback(BillerCallbackCommand command);

    /** A customer asks for the money of a completed payment back (FR-27). */
    RefundRequestView requestRefund(UUID paymentId, UUID requestedBy, String reason);

    /** Support approves or declines a refund request. Approval credits the total to the customer wallet once. */
    RefundRequestView decideRefund(long requestId, boolean approve, Long staffUserId, String decisionReason,
                                   String actor);

    List<RefundRequestView> listRefundRequests(RefundStatus status);
}
