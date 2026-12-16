package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.infrastructure.money.WireMoney;
import com.paylink.common.ApiException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public class AquaCoAdapter implements BillerAdapter {

    private static final Pattern BILL_ID = Pattern.compile("<aqua:BillId>(.*?)</aqua:BillId>");
    private static final Pattern BILL_AMOUNT = Pattern.compile("<aqua:BillAmount>(.*?)</aqua:BillAmount>");
    private static final Pattern STATUS = Pattern.compile("<aqua:Status>(.*?)</aqua:Status>");
    private static final Pattern BILLER_REF = Pattern.compile("<aqua:BillerReference>(.*?)</aqua:BillerReference>");
    private static final Pattern ERROR_CODE = Pattern.compile("<aqua:ErrorCode>(.*?)</aqua:ErrorCode>");
    private static final Pattern REASON = Pattern.compile("<aqua:Reason>(.*?)</aqua:Reason>");

    private final String baseUrl;
    private final RestClient http;

    public AquaCoAdapter(String baseUrl, RestClient http) {
        this.baseUrl = baseUrl;
        this.http = http;
    }

    @Override
    public InquiryResult inquiry(Map<String, String> customerInput) {
        String account = customerInput.entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase("AccountNumber"))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse("");
        String body = "<aqua:InquiryRequest xmlns:aqua=\"urn:aquaco:v1\">"
                + "<aqua:AccountNumber>" + account + "</aqua:AccountNumber>"
                + "</aqua:InquiryRequest>";
        String xml = http.post()
                .uri(baseUrl + "/mock/aquaco/inquiry")
                .contentType(MediaType.APPLICATION_XML)
                .body(body)
                .retrieve()
                .body(String.class);
        String billId = match(BILL_ID, xml);
        String amount = match(BILL_AMOUNT, xml);
        if (billId == null || amount == null) {
            throw ApiException.unprocessable("BILLER_INQUIRY_FAILED", "AquaCo inquiry failed");
        }
        return InquiryResult.of(billId, WireMoney.fromWire(amount));
    }

    @Override
    public PaymentResult pay(BillerRequest req) {
        try {
            String body = "<aqua:PaymentRequest xmlns:aqua=\"urn:aquaco:v1\">"
                    + "<aqua:BillId>" + req.billId() + "</aqua:BillId>"
                    + "<aqua:Amount>" + WireMoney.toWire(req.amount()) + "</aqua:Amount>"
                    + "<aqua:PaymentReference>" + req.paymentReference() + "</aqua:PaymentReference>"
                    + "<aqua:IdempotencyKey>" + req.idempotencyKey() + "</aqua:IdempotencyKey>"
                    + "</aqua:PaymentRequest>";
            String xml = http.post()
                    .uri(baseUrl + "/mock/aquaco/pay")
                    .contentType(MediaType.APPLICATION_XML)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            String status = match(STATUS, xml);
            String ref = match(BILLER_REF, xml);
            if ("confirmed".equalsIgnoreCase(status)) {
                return PaymentResult.confirmed(ref);
            }
            if ("refused".equalsIgnoreCase(status)) {
                return PaymentResult.refused(ref, match(ERROR_CODE, xml), match(REASON, xml));
            }
            return PaymentResult.unknown(ref);
        } catch (RestClientException e) {
            return PaymentResult.unknown(req.paymentReference());
        }
    }

    @Override
    public PaymentResult queryStatus(String billerReference) {
        try {
            String body = "<aqua:StatusRequest xmlns:aqua=\"urn:aquaco:v1\">"
                    + "<aqua:BillerReference>" + billerReference + "</aqua:BillerReference>"
                    + "</aqua:StatusRequest>";
            String xml = http.post()
                    .uri(baseUrl + "/mock/aquaco/status")
                    .contentType(MediaType.APPLICATION_XML)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            String status = match(STATUS, xml);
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

    private static String match(Pattern pattern, String text) {
        if (text == null) {
            return null;
        }
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group(1) : null;
    }
}