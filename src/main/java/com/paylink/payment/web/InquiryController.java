package com.paylink.payment.web;

import com.paylink.common.Money;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * A bill inquiry: the bill, the fee and the total before the customer pays (FR-8). No money moves and no hold is
 * created; the inquiry only stays valid for the configured number of minutes.
 */
@RestController
@RequestMapping("/api/inquiries")
@Tag(name = "Bill inquiry", description = "What a bill costs, with the fee and the total (FR-8)")
public class InquiryController {

    /** Body of an inquiry. amount is only used by a mobile top-up, where the customer types the amount. */
    public record InquiryRequest(UUID accountId, long billerServiceId, Map<String, String> inputs, BigDecimal amount) {
    }

    private final PaymentService payments;

    public InquiryController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ask a biller what a bill costs, with the service fee and the total")
    public InquiryView inquire(@RequestBody InquiryRequest request,
                               @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        Money amount = request.amount() == null ? Money.ZERO : Money.ofExact(request.amount());
        return payments.inquire(new InquiryCommand(request.accountId(), request.billerServiceId(), request.inputs(),
                amount, actor));
    }

    @GetMapping("/{inquiryReference}")
    @Operation(summary = "One inquiry by its reference")
    public InquiryView inquiry(@PathVariable("inquiryReference") String inquiryReference) {
        return payments.getInquiry(inquiryReference);
    }
}
