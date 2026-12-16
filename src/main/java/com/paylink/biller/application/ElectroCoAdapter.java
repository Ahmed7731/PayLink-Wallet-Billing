package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.infrastructure.money.WireMoney;
import com.paylink.common.ApiException;
import java.util.Map;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public class ElectroCoAdapter implements BillerAdapter {

    private final String baseUrl;
    private final RestClient http;

    public ElectroCoAdapter(String baseUrl, RestClient http) {
        this.baseUrl = baseUrl;
        this.http = http;
    }

    @Override
    public InquiryResult inquiry(Map<String, String> customerInput) {
        Map<?, ?> resp = http.post()
                .uri(baseUrl + "/mock/electroco/inquiry")
                .body(customerInput)
                .retrieve()
                .body(Map.class);
        if (resp == null || resp.containsKey("errorCode")) {
            throw ApiException.unprocessable("BILLER_INQUIRY_FAILED", "ElectroCo inquiry failed");
        }
        return InquiryResult.of(String.valueOf(resp.get("billId")),
                WireMoney.fromWire(String.valueOf(resp.get("billAmount"))));
    }

    @Override
    public PaymentResult pay(BillerRequest request) {
        try {
            Map<?, ?> resp = http.post()
                    .uri(baseUrl + "/mock/electroco/pay")
                    .body(request)
                    .retrieve()
                    .body(Map.class);
            if (resp == null || resp.get("status") == null) {
                return PaymentResult.unknown(request.paymentReference());
            }
            String status = String.valueOf(resp.get("status"));
            String ref = resp.get("billerReference") == null
                    ? null : String.valueOf(resp.get("billerReference"));
            if ("confirmed".equalsIgnoreCase(status)) {
                return PaymentResult.confirmed(ref);
            }
            if ("refused".equalsIgnoreCase(status)) {
                return PaymentResult.refused(ref,
                        String.valueOf(resp.get("errorCode")),
                        String.valueOf(resp.get("reason")));
            }
            return PaymentResult.unknown(ref);
        } catch (RestClientException e) {
            return PaymentResult.unknown(request.paymentReference());
        }
    }

    @Override
    public PaymentResult queryStatus(String billerReference) {
        try {
            Map<?, ?> resp = http.post()
                    .uri(baseUrl + "/mock/electroco/status")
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
}