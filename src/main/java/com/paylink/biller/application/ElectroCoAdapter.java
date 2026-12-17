package com.paylink.biller.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * ElectroCo v2 adapter: field names changed (meter, billRef), amounts in piasters,
 * and every request is signed with HMAC-SHA256 over METHOD + "\n" + PATH + "\n" + BODY.
 */
public class ElectroCoAdapter implements BillerAdapter {

    public static final String DEFAULT_SIGNING_SECRET = "electroco-v2-signing-secret";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final String baseUrl;
    private final String signingSecret;
    private final RestClient http;

    public ElectroCoAdapter(String baseUrl, RestClient http) {
        this(baseUrl, DEFAULT_SIGNING_SECRET, http);
    }

    public ElectroCoAdapter(String baseUrl, String signingSecret, RestClient http) {
        this.baseUrl = baseUrl;
        this.signingSecret = signingSecret;
        this.http = http;
    }

    public static String sign(String secret, String method, String path, String body) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            String canonical = method + "\n" + path + "\n" + body;
            return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Could not sign ElectroCo v2 request", e);
        }
    }

    @Override
    public InquiryResult inquiry(Map<String, String> customerInput) {
        String meter = customerInput.entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase("meterNumber") || e.getKey().equalsIgnoreCase("meter"))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse("");
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("meter", meter);
        Map<?, ?> resp = post("/mock/electroco/v2/inquiry", request);
        if (resp == null || resp.containsKey("errorCode")) {
            throw ApiException.unprocessable("BILLER_INQUIRY_FAILED", "ElectroCo v2 inquiry failed");
        }
        String billRef = String.valueOf(resp.get("billRef"));
        long piasters = longValue(resp.get("billAmountPiasters"));
        return InquiryResult.of(billRef, fromPiasters(piasters));
    }

    @Override
    public PaymentResult pay(BillerRequest request) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("billRef", request.billId());
            body.put("amountPiasters", toPiasters(request.amount()));
            body.put("paymentReference", request.paymentReference());
            body.put("idempotencyKey", request.idempotencyKey());
            Map<?, ?> resp = post("/mock/electroco/v2/pay", body);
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
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("billerReference", billerReference);
            Map<?, ?> resp = post("/mock/electroco/v2/status", body);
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

    private Map<?, ?> post(String path, Map<String, Object> request) {
        String bodyJson;
        try {
            bodyJson = JSON.writeValueAsString(request);
        } catch (JsonProcessingException e) {
            throw new ApiException(500, "JSON_ERROR", "Could not serialize ElectroCo v2 request");
        }
        String signature = sign(signingSecret, "POST", path, bodyJson);
        return http.post()
                .uri(baseUrl + path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-ElectroCo-Signature", signature)
                .body(bodyJson)
                .retrieve()
                .body(Map.class);
    }

    private static long toPiasters(Money money) {
        return money.amount().movePointRight(2).longValueExact();
    }

    private static Money fromPiasters(long piasters) {
        return Money.of(BigDecimal.valueOf(piasters, 2));
    }

    private static long longValue(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }
}