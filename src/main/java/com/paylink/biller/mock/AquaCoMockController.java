package com.paylink.biller.mock;

import com.paylink.common.Money;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controllable mock for AquaCo: SOAP-style XML over HTTP, 2-4s delay,
 * rejects amounts above the bill with ERR_AMOUNT_EXCEEDS_BILL (hard case 3).
 */
@RestController
@RequestMapping("/mock/aquaco")
public class AquaCoMockController {

    private static final Pattern ACCOUNT = Pattern.compile("<aqua:AccountNumber>(.*?)</aqua:AccountNumber>");
    private static final Pattern BILL_ID = Pattern.compile("<aqua:BillId>(.*?)</aqua:BillId>");
    private static final Pattern AMOUNT = Pattern.compile("<aqua:Amount>(.*?)</aqua:Amount>");
    private static final Pattern PAYMENT_REF = Pattern.compile("<aqua:PaymentReference>(.*?)</aqua:PaymentReference>");
    private static final Pattern IDEM_KEY = Pattern.compile("<aqua:IdempotencyKey>(.*?)</aqua:IdempotencyKey>");
    private static final Pattern BILLER_REF = Pattern.compile("<aqua:BillerReference>(.*?)</aqua:BillerReference>");

    private static final String XML_HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
    private static final Money AQUA_BILL = Money.of("120.00");

    private final MockFaultState state = new MockFaultState();
    private final int inquiryDelayMs;
    private final int payDelayMs;

    /** Default constructor used by Spring: keeps the brief's 2s inquiry and 3s pay delays. */
    public AquaCoMockController() {
        this(2000, 3000);
    }

    /** Test constructor: allows fast tests without waiting the real delays. */
    public AquaCoMockController(int inquiryDelayMs, int payDelayMs) {
        this.inquiryDelayMs = inquiryDelayMs;
        this.payDelayMs = payDelayMs;
    }

    @PostMapping("/__control/fault")
    public Map<String, Object> setFault(@RequestBody Map<String, Object> body) {
        String m = String.valueOf(body.getOrDefault("mode", "normal")).toUpperCase(Locale.ROOT);
        int delay = ((Number) body.getOrDefault("delayMs", 0)).intValue();
        String code = String.valueOf(body.getOrDefault("errorCode", "ERR_MOCK_FAULT"));
        int count = ((Number) body.getOrDefault("count", 1)).intValue();
        String target = String.valueOf(body.getOrDefault("target", "both"));
        state.set(MockFaultState.Mode.valueOf(m), delay, code, count, target);
        return Map.of("ok", true);
    }

    @GetMapping("/__control/state")
    public Map<String, Object> state() {
        return Map.of(
                "mode", state.mode().name().toLowerCase(Locale.ROOT),
                "target", state.target(),
                "count", state.count());
    }

    @PostMapping("/__control/reset")
    public Map<String, Object> reset() {
        state.reset();
        return Map.of("ok", true);
    }

    @PostMapping(value = "/inquiry", produces = MediaType.APPLICATION_XML_VALUE)
    public String inquiry(@RequestBody String xml) throws InterruptedException {
        Thread.sleep(inquiryDelayMs);
        MockFaultState.AppliedFault fault = state.applyToRequest("inquiry");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            Thread.sleep(11_000);
            return fault("ERR_TIMEOUT");
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return fault(fault.errorCode());
        }
        String account = match(ACCOUNT, xml);
        if (account == null || account.isBlank()) {
            return XML_HEADER + "<aqua:InquiryResponse xmlns:aqua=\"urn:aquaco:v1\">"
                    + "<aqua:Status>refused</aqua:Status>"
                    + "<aqua:ErrorCode>ERR_ACCOUNT_REQUIRED</aqua:ErrorCode>"
                    + "<aqua:Reason>AccountNumber is required</aqua:Reason>"
                    + "</aqua:InquiryResponse>";
        }
        return XML_HEADER + "<aqua:InquiryResponse xmlns:aqua=\"urn:aquaco:v1\">"
                + "<aqua:BillId>AQ-7001</aqua:BillId>"
                + "<aqua:BillAmount>" + AQUA_BILL.amount().toPlainString() + "</aqua:BillAmount>"
                + "<aqua:Currency>EGP</aqua:Currency>"
                + "</aqua:InquiryResponse>";
    }

    @PostMapping(value = "/pay", produces = MediaType.APPLICATION_XML_VALUE)
    public String pay(@RequestBody String xml) throws InterruptedException {
        Thread.sleep(payDelayMs);
        MockFaultState.AppliedFault fault = state.applyToRequest("pay");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            Thread.sleep(11_000);
            return fault("ERR_TIMEOUT");
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return fault(fault.errorCode());
        }
        if (fault.mode() == MockFaultState.Mode.REFUSE) {
            return refused(fault.errorCode(), "mock refusal");
        }

        String billId = match(BILL_ID, xml);
        String amountText = match(AMOUNT, xml);
        String paymentRef = match(PAYMENT_REF, xml);
        String idemKey = match(IDEM_KEY, xml);

        if (billId == null || amountText == null || paymentRef == null || idemKey == null) {
            return refused("ERR_INVALID_REQUEST", "Missing required XML fields");
        }

        Money amount;
        try {
            amount = Money.of(new BigDecimal(amountText.trim()));
        } catch (NumberFormatException e) {
            return refused("ERR_INVALID_AMOUNT", "Amount is not a valid decimal");
        }

        if (amount.isGreaterThan(AQUA_BILL)) {
            return refused("ERR_AMOUNT_EXCEEDS_BILL", "Amount is greater than the bill amount");
        }

        String billerReference = billId + "-PAY-" + paymentRef;
        return XML_HEADER + "<aqua:PaymentResponse xmlns:aqua=\"urn:aquaco:v1\">"
                + "<aqua:Status>confirmed</aqua:Status>"
                + "<aqua:BillerReference>" + billerReference + "</aqua:BillerReference>"
                + "</aqua:PaymentResponse>";
    }

    @PostMapping(value = "/status", produces = MediaType.APPLICATION_XML_VALUE)
    public String status(@RequestBody String xml) throws InterruptedException {
        MockFaultState.AppliedFault fault = state.applyToRequest("status");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            return XML_HEADER + "<aqua:StatusResponse xmlns:aqua=\"urn:aquaco:v1\">"
                    + "<aqua:Status>unknown</aqua:Status>"
                    + "</aqua:StatusResponse>";
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return fault(fault.errorCode());
        }
        String ref = match(BILLER_REF, xml);
        if (ref == null || ref.isBlank()) {
            return XML_HEADER + "<aqua:StatusResponse xmlns:aqua=\"urn:aquaco:v1\">"
                    + "<aqua:Status>unknown</aqua:Status>"
                    + "</aqua:StatusResponse>";
        }
        return XML_HEADER + "<aqua:StatusResponse xmlns:aqua=\"urn:aquaco:v1\">"
                + "<aqua:Status>confirmed</aqua:Status>"
                + "<aqua:BillerReference>" + ref + "</aqua:BillerReference>"
                + "</aqua:StatusResponse>";
    }

    private static String refused(String errorCode, String reason) {
        return XML_HEADER + "<aqua:PaymentResponse xmlns:aqua=\"urn:aquaco:v1\">"
                + "<aqua:Status>refused</aqua:Status>"
                + "<aqua:ErrorCode>" + errorCode + "</aqua:ErrorCode>"
                + "<aqua:Reason>" + reason + "</aqua:Reason>"
                + "</aqua:PaymentResponse>";
    }

    private static String fault(String errorCode) {
        return XML_HEADER + "<aqua:Fault xmlns:aqua=\"urn:aquaco:v1\">"
                + "<aqua:ErrorCode>" + errorCode + "</aqua:ErrorCode>"
                + "</aqua:Fault>";
    }

    private static String match(Pattern pattern, String text) {
        if (text == null) {
            return null;
        }
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group(1) : null;
    }
}