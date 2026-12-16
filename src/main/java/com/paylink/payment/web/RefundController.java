package com.paylink.payment.web;

import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.RefundRequestView;
import com.paylink.payment.api.RefundStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Support approves or declines the refund requests of completed payments (FR-27, decision A-24). An approved
 * request credits the total once to the wallet of the customer and keeps the payment Completed.
 */
@RestController
@RequestMapping("/api/refund-requests")
@Tag(name = "Refunds", description = "Refund requests of completed payments (FR-27)")
public class RefundController {

    /** Body of a decision. staffUserId is the staff user who decided. */
    public record DecisionRequest(Long staffUserId, String reason) {
    }

    private final PaymentService payments;

    public RefundController(PaymentService payments) {
        this.payments = payments;
    }

    @GetMapping
    @Operation(summary = "The refund requests, or only those in one status")
    public List<RefundRequestView> requests(@RequestParam(value = "status", required = false) RefundStatus status) {
        return payments.listRefundRequests(status);
    }

    @PostMapping("/{requestId}/approve")
    @Operation(summary = "Approve a refund request: the total goes back to the customer wallet once")
    public RefundRequestView approve(@PathVariable("requestId") long requestId, @RequestBody DecisionRequest request,
                                     @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        return payments.decideRefund(requestId, true, request.staffUserId(), request.reason(), actor);
    }

    @PostMapping("/{requestId}/decline")
    @Operation(summary = "Decline a refund request: no money moves")
    public RefundRequestView decline(@PathVariable("requestId") long requestId, @RequestBody DecisionRequest request,
                                     @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        return payments.decideRefund(requestId, false, request.staffUserId(), request.reason(), actor);
    }
}
