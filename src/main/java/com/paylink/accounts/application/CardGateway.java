package com.paylink.accounts.application;

import com.paylink.common.Money;

/** The simulated card payment provider used for top-ups. */
public interface CardGateway {

    /** Throws a 422 ApiException with code CARD_DECLINED when the card is refused. */
    void charge(String cardNumber, Money amount);
}
