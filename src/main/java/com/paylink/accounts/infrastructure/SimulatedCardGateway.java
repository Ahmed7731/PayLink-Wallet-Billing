package com.paylink.accounts.infrastructure;

import com.paylink.accounts.application.CardGateway;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import org.springframework.stereotype.Component;

/**
 * A fake card provider for the demo and the tests. Every valid card number is accepted,
 * except numbers that end with 0002, which are always declined. Card numbers are never stored.
 */
@Component
public class SimulatedCardGateway implements CardGateway {

    @Override
    public void charge(String cardNumber, Money amount) {
        if (cardNumber == null || !cardNumber.matches("^[0-9]{13,19}$")) {
            throw ApiException.badRequest("INVALID_CARD", "The card number must have 13 to 19 digits");
        }
        if (cardNumber.endsWith("0002")) {
            throw ApiException.unprocessable("CARD_DECLINED", "The card was declined");
        }
    }
}
