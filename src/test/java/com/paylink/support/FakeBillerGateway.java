package com.paylink.support;

import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.payment.application.BillerAnswer;
import com.paylink.payment.application.BillerGateway;
import com.paylink.payment.application.BillerOutcome;
import com.paylink.payment.application.InquiryAnswer;

/**
 * A biller for the tests of the payment flow. The test sets what the biller says and reads how often it was called,
 * so "the biller is not called" and "the biller is called once" can be checked.
 */
public class FakeBillerGateway implements BillerGateway {

    /** The bill the biller reports for a real bill. */
    public Money billAmount = Money.of("350.00");
    /** What the biller answers when the payment is sent. */
    public BillerOutcome paymentOutcome = BillerOutcome.CONFIRMED;
    /** What the biller answers to a status query. */
    public BillerOutcome queryOutcome = BillerOutcome.UNKNOWN;
    /** True when the biller does not know the meter number. */
    public boolean inquiryFails;

    public int inquiries;
    public int payments;
    public int queries;
    public String lastBillerReference;

    @Override
    public InquiryAnswer inquire(BillerServiceView service, String inputValues, Money requestedAmount) {
        inquiries++;
        if (inquiryFails) {
            return InquiryAnswer.notFound("The biller does not know this number");
        }
        if (requestedAmount != null && requestedAmount.isPositive()) {
            return InquiryAnswer.found(requestedAmount);
        }
        return InquiryAnswer.found(billAmount);
    }

    @Override
    public BillerAnswer pay(BillerServiceView service, String billerReference, String inputValues,
                            Money totalAmount) {
        payments++;
        lastBillerReference = billerReference;
        return new BillerAnswer(paymentOutcome, billerReference, reasonOf(paymentOutcome));
    }

    @Override
    public BillerAnswer query(BillerServiceView service, String billerReference) {
        queries++;
        return new BillerAnswer(queryOutcome, billerReference, reasonOf(queryOutcome));
    }

    private static String reasonOf(BillerOutcome outcome) {
        if (outcome == BillerOutcome.REFUSED) {
            return "The biller refused the payment: the account is closed";
        }
        return null;
    }
}
