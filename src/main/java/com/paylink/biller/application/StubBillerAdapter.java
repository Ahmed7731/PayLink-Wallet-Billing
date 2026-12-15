package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import java.util.Map;

/**
 * Do-nothing implementation of BillerAdapter used to prove the interface is wired in
 * before the concrete adapters exist (Task 1).
 */
public class StubBillerAdapter implements BillerAdapter {

    @Override
    public InquiryResult inquiry(Map<String, String> customerInput) {
        throw new UnsupportedOperationException("StubBillerAdapter.inquiry");
    }

    @Override
    public PaymentResult pay(BillerRequest request) {
        throw new UnsupportedOperationException("StubBillerAdapter.pay");
    }

    @Override
    public PaymentResult queryStatus(String billerReference) {
        throw new UnsupportedOperationException("StubBillerAdapter.queryStatus");
    }
}