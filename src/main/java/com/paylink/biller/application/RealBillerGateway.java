package com.paylink.biller.application;

import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.common.Money;
import com.paylink.payment.api.BillerAnswer;
import com.paylink.payment.api.BillerGateway;
import com.paylink.payment.api.BillerOutcome;
import com.paylink.payment.api.InquiryAnswer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridges Payment Processing's BillerGateway port to the real Biller Integration adapters (FR-15).
 * Replaces MockBillerGateway in the live Spring application.
 */
public class RealBillerGateway implements BillerGateway {

    private final BillerAdapterFactory factory;
    private final String callbackUrl;
    private final Map<String, String> billIds = new ConcurrentHashMap<>();

    public RealBillerGateway(BillerAdapterFactory factory, String callbackUrl) {
        this.factory = factory;
        this.callbackUrl = callbackUrl;
    }

    @Override
    public InquiryAnswer inquire(BillerServiceView service, String inputValues, Money requestedAmount) {
        BillerAdapter adapter;
        try {
            adapter = factory.getAdapter(adapterCode(service));
        } catch (RuntimeException e) {
            return InquiryAnswer.notFound(e.getMessage());
        }
        Map<String, String> inputs = parseInputs(inputValues);
        if (service.serviceType() == ServiceType.MOBILE
                && requestedAmount != null && requestedAmount.isPositive()) {
            inputs.put("amount", requestedAmount.amount().toPlainString());
        }
        try {
            InquiryResult result = adapter.inquiry(inputs);
            billIds.put(cacheKey(service, inputValues), result.billId());
            return InquiryAnswer.found(result.billAmount());
        } catch (RuntimeException e) {
            return InquiryAnswer.notFound(e.getMessage() == null ? "The biller inquiry failed" : e.getMessage());
        }
    }

    @Override
    public BillerAnswer pay(BillerServiceView service, String billerReference, String inputValues, Money billAmount) {
        BillerAdapter adapter;
        try {
            adapter = factory.getAdapter(adapterCode(service));
        } catch (RuntimeException e) {
            return new BillerAnswer(BillerOutcome.UNKNOWN, billerReference, e.getMessage());
        }
        String billId = billIds.getOrDefault(cacheKey(service, inputValues), billerReference);
        BillerRequest request = new BillerRequest(
                billerReference,
                billerReference,
                billAmount,
                billId,
                service.serviceType() == ServiceType.MOBILE ? callbackUrl : null);
        PaymentResult result = adapter.pay(request);
        return new BillerAnswer(
                mapOutcome(result),
                result.billerReference() != null ? result.billerReference() : billerReference,
                result.reason() != null ? result.reason() : result.errorCode());
    }

    @Override
    public BillerAnswer query(BillerServiceView service, String billerReference) {
        BillerAdapter adapter;
        try {
            adapter = factory.getAdapter(adapterCode(service));
        } catch (RuntimeException e) {
            return new BillerAnswer(BillerOutcome.UNKNOWN, billerReference, e.getMessage());
        }
        PaymentResult result = adapter.queryStatus(billerReference);
        return new BillerAnswer(
                mapOutcome(result),
                result.billerReference() != null ? result.billerReference() : billerReference,
                result.reason() != null ? result.reason() : result.errorCode());
    }

    private static BillerOutcome mapOutcome(PaymentResult result) {
        return switch (result.outcome()) {
            case CONFIRMED -> BillerOutcome.CONFIRMED;
            case REFUSED -> BillerOutcome.REFUSED;
            case ACCEPTED, UNKNOWN -> BillerOutcome.UNKNOWN;
            default -> BillerOutcome.UNKNOWN;
        };
    }

    private static String adapterCode(BillerServiceView service) {
        if (service.billerCode() != null && !service.billerCode().isBlank()) {
            return service.billerCode().trim().toUpperCase();
        }
        if (service.serviceType() == null) {
            return "";
        }
        return switch (service.serviceType()) {
            case ELECTRICITY -> "ELECTROCO";
            case WATER -> "AQUACO";
            case MOBILE -> "TOPUPNET";
            default -> service.serviceType().name();
        };
    }

    private static String cacheKey(BillerServiceView service, String inputValues) {
        return adapterCode(service) + "|" + (inputValues == null ? "" : inputValues);
    }

    private static Map<String, String> parseInputs(String inputValues) {
        Map<String, String> map = new LinkedHashMap<>();
        if (inputValues == null || inputValues.isBlank()) {
            return map;
        }
        for (String part : inputValues.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                map.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }
        return map;
    }
}