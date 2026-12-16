package com.paylink.payment.infrastructure;

import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.common.Money;
import com.paylink.payment.application.BillerAnswer;
import com.paylink.payment.application.BillerGateway;
import com.paylink.payment.application.BillerOutcome;
import com.paylink.payment.application.InquiryAnswer;

/**
 * A stand-in for the billers until the Biller Integration module of Mark Emad provides the real adapters
 * (FR-15). It speaks for ElectroCo, AquaCo and TopUpNet with fixed, documented rules, so the flow, the hard cases
 * and the demo can be reproduced:
 *
 * <ul>
 *   <li>an input value of exactly 00000000 is an unknown meter: the inquiry finds nothing (FR-8 scenario 4)</li>
 *   <li>an input value that ends with 9 makes the biller refuse the payment (hard case 3)</li>
 *   <li>an input value that ends with 8 makes the biller never answer: the payment becomes Unknown (hard case 2)</li>
 *   <li>every other payment is confirmed at once</li>
 * </ul>
 *
 * The bill of a real bill is fixed per service type. A mobile top-up uses the amount the customer typed
 * (decision A-16). This class is replaced, not edited, when the real adapters arrive: it implements the same port.
 */
public class MockBillerGateway implements BillerGateway {

    private static final Money ELECTRICITY_BILL = Money.of("350.00");
    private static final Money WATER_BILL = Money.of("120.00");
    private static final Money INTERNET_BILL = Money.of("250.00");

    @Override
    public InquiryAnswer inquire(BillerServiceView service, String inputValues, Money requestedAmount) {
        String marker = lastValue(inputValues);
        if (marker.equals("00000000")) {
            return InquiryAnswer.notFound("The biller does not know this number");
        }
        if (service.serviceType() == ServiceType.MOBILE) {
            if (requestedAmount == null || !requestedAmount.isPositive()) {
                return InquiryAnswer.notFound("A top-up needs the amount the customer wants to buy");
            }
            return InquiryAnswer.found(requestedAmount);
        }
        return InquiryAnswer.found(defaultBill(service.serviceType()));
    }

    @Override
    public BillerAnswer pay(BillerServiceView service, String billerReference, String inputValues,
                            Money totalAmount) {
        String marker = lastValue(inputValues);
        if (marker.endsWith("8")) {
            return new BillerAnswer(BillerOutcome.UNKNOWN, billerReference, "The biller did not answer");
        }
        if (marker.endsWith("9")) {
            return new BillerAnswer(BillerOutcome.REFUSED, billerReference,
                    "The biller refused the payment: the account is closed");
        }
        return new BillerAnswer(BillerOutcome.CONFIRMED, billerReference, null);
    }

    @Override
    public BillerAnswer query(BillerServiceView service, String billerReference) {
        return new BillerAnswer(BillerOutcome.UNKNOWN, billerReference, "The biller still has no answer");
    }

    private static Money defaultBill(ServiceType type) {
        switch (type) {
            case ELECTRICITY:
                return ELECTRICITY_BILL;
            case WATER:
                return WATER_BILL;
            case INTERNET:
                return INTERNET_BILL;
            default:
                return ELECTRICITY_BILL;
        }
    }

    /** The last value of the flattened inputs, for example "12345678" of "meterNumber=12345678". */
    private static String lastValue(String inputValues) {
        if (inputValues == null || inputValues.isBlank()) {
            return "";
        }
        String[] parts = inputValues.split(";");
        String last = parts[parts.length - 1].trim();
        int equals = last.indexOf('=');
        return equals < 0 ? last : last.substring(equals + 1).trim();
    }
}
