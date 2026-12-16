package com.paylink.payment.application;

import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;

/**
 * The port Payment Processing uses to talk to a biller. It is the seam of the Biller Integration module (pattern 4
 * of docs/patterns/README.md): the adapters that speak REST/JSON, SOAP-style XML or the asynchronous TopUpNet flow
 * live there and implement this interface, so a new biller changes nothing in this module (FR-15, NFR-4).
 *
 * The implementation must give up after the configured biller timeout and answer UNKNOWN, never wait forever.
 */
public interface BillerGateway {

    /** Asks what a bill costs. requestedAmount is the amount of a mobile top-up, or 0.00 for a real bill. */
    InquiryAnswer inquire(BillerServiceView service, String inputValues, Money requestedAmount);

    /** Sends the payment. The biller is never called inside a database transaction. */
    BillerAnswer pay(BillerServiceView service, String billerReference, String inputValues, Money totalAmount);

    /** Asks again about a payment that is Unknown, using the reference of the biller (FR-13). */
    BillerAnswer query(BillerServiceView service, String billerReference);
}
