package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.CallbackPayload;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public class TopUpNetAdapter implements BillerAdapter {

    private final String baseUrl;
    private final String expectedSecret;
    private final RestClient http;

    public TopUpNetAdapter(String baseUrl, String expectedSecret, RestClient http) {
        this.baseUrl = baseUrl;
        this.expectedSecret = expectedSecret;
        this.http = http;
    }

    @Override
    public InquiryResult inquiry(Map<String, String> customerInput) {
        String amountText = customerInput.get("amount");
        if (amountText == null || amountText.isBlank()) {
            throw ApiException.badRequest("INVALID_AMOUNT", "Top-up amount is required");
        }
        try {
            Money amount = Money.ofExact(new BigDecimal(amountText));
            if (!amount.isPositive()) {
                throw ApiException.badRequest("INVALID_AMOUNT", "Top-up amount must be greater than 0");
            }
            return InquiryResult.of("TU-INQUIRY", amount);
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("INVALID_AMOUNT", "Top-up amount is not a valid decimal");
        }
    }

    @Override
    public PaymentResult pay(BillerRequest req) {
        try {
            Map<?, ?> resp = http.post()
                    .uri(baseUrl + "/mock/topupnet/topup")
                    .body(req)
                    .retrieve()
                    .body(Map.class);
            if (resp == null) {
                return PaymentResult.unknown(req.paymentReference());
            }
            String status = String.valueOf(resp.get("status"));
            String ref = resp.get("topupReference") == null
                    ? null : String.valueOf(resp.get("topupReference"));
            if ("accepted".equalsIgnoreCase(status)) {
                return PaymentResult.accepted(ref);
            }
            return PaymentResult.unknown(ref);
        } catch (RestClientException e) {
            return PaymentResult.unknown(req.paymentReference());
        }
    }

    @Override
    public PaymentResult queryStatus(String billerReference) {
        try {
            Map<?, ?> resp = http.post()
                    .uri(baseUrl + "/mock/topupnet/status")
                    .body(Map.of("billerReference", billerReference))
                    .retrieve()
                    .body(Map.class);
            if (resp == null || resp.get("status") == null) {
                return PaymentResult.unknown(billerReference);
            }
            String status = String.valueOf(resp.get("status"));
            if ("confirmed".equalsIgnoreCase(status)) {
                return PaymentResult.confirmed(billerReference);
            }
            if ("refused".equalsIgnoreCase(status)) {
                return PaymentResult.refused(billerReference, "ERR_REFUSED", "refused");
            }
            return PaymentResult.unknown(billerReference);
        } catch (RestClientException e) {
            return PaymentResult.unknown(billerReference);
        }
    }

    public PaymentResult handleCallback(CallbackPayload payload) {
        if (expectedSecret != null && !expectedSecret.equals(payload.secretHeader())) {
            throw ApiException.conflict("INVALID_CALLBACK_SECRET", "Callback secret mismatch");
        }
        if (payload.outcome() == null) {
            return PaymentResult.unknown(payload.billerReference());
        }
        return switch (payload.outcome().toLowerCase()) {
            case "success" -> PaymentResult.confirmed(payload.billerReference());
            case "failed" -> PaymentResult.refused(payload.billerReference(),
                    "ERR_CALLBACK_FAILED", payload.reason());
            default -> PaymentResult.unknown(payload.billerReference());
        };
    }
}