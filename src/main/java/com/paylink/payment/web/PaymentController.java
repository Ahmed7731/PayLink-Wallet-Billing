package com.paylink.payment.web;

import com.paylink.payment.api.BillerCallbackCommand;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentTransitionView;
import com.paylink.payment.api.PaymentView;
import com.paylink.payment.api.RefundRequestView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Paying a bill from the wallet (FR-9 to FR-14).
 *
 * The header X-Idempotency-Key is required on the payment call: a repeated request with the same key returns the
 * same payment and moves no money a second time (FR-10). The header X-Actor is written to the audit log.
 */
@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "Pay a bill, follow its states, late biller callbacks and refund requests")
public class PaymentController {

    /** Body of a payment. The customer pays the inquiry he was shown. */
    public record PayRequest(UUID accountId, UUID agentId, String inquiryReference) {
    }

    /** Body of a biller callback. outcome is CONFIRMED or REFUSED. */
    public record CallbackRequest(String billerReference, String eventId, String outcome, String reason) {
    }

    /** Body of a refund request of a completed payment. */
    public record RefundRequestBody(UUID requestedBy, String reason) {
    }

    private final PaymentService payments;

    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Pay a bill from the wallet. The same idempotency key never pays twice")
    public PaymentView pay(@RequestBody PayRequest request,
                           @RequestHeader("X-Idempotency-Key") String idempotencyKey,
                           @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        return payments.pay(new InitiatePaymentCommand(request.accountId(), request.agentId(),
                request.inquiryReference(), idempotencyKey, actor));
    }

    @GetMapping("/{paymentId}")
    @Operation(summary = "One payment with its current state")
    public PaymentView payment(@PathVariable("paymentId") UUID paymentId) {
        return payments.getPayment(paymentId);
    }

    @GetMapping
    @Operation(summary = "A payment by its reference, or the payments of one account")
    public List<PaymentView> payments(@RequestParam(value = "reference", required = false) String reference,
                                      @RequestParam(value = "accountId", required = false) UUID accountId,
                                      @RequestParam(value = "page", defaultValue = "0") int page,
                                      @RequestParam(value = "size", defaultValue = "20") int size) {
        if (reference != null && !reference.isBlank()) {
            return List.of(payments.getPaymentByReference(reference));
        }
        return payments.listPaymentsOfAccount(accountId, page, size);
    }

    @GetMapping("/{paymentId}/transitions")
    @Operation(summary = "Every state change of the payment, oldest first")
    public List<PaymentTransitionView> transitions(@PathVariable("paymentId") UUID paymentId) {
        return payments.history(paymentId);
    }

    @PostMapping("/{paymentId}/status-queries")
    @Operation(summary = "Ask the biller again about an Unknown payment, with the original biller reference")
    public PaymentView queryStatus(@PathVariable("paymentId") UUID paymentId,
                                   @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        return payments.queryStatus(paymentId, actor);
    }

    @PostMapping("/callbacks")
    @Operation(summary = "A late answer of a biller. A duplicate callback changes no money")
    public PaymentView callback(@RequestBody CallbackRequest request) {
        return payments.applyCallback(new BillerCallbackCommand(request.billerReference(), request.eventId(),
                request.outcome(), request.reason()));
    }

    @PostMapping("/{paymentId}/refund-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ask for the money of a completed payment back")
    public RefundRequestView requestRefund(@PathVariable("paymentId") UUID paymentId,
                                           @RequestBody RefundRequestBody request) {
        return payments.requestRefund(paymentId, request.requestedBy(), request.reason());
    }
}
