package com.paylink.notifications.domain;

/** Observer: anything that wants to react to a final payment result. */
public interface PaymentObserver {

    void onPaymentEvent(PaymentEvent event);
}
