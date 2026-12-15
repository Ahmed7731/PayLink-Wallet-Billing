package com.paylink.common;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An amount of money in EGP. It always has exactly two decimal places and never uses float or double.
 */
public record Money(BigDecimal amount) implements Comparable<Money> {

    public static final String CURRENCY = "EGP";
    public static final Money ZERO = new Money(BigDecimal.ZERO);

    public Money {
        if (amount == null) {
            throw new IllegalArgumentException("amount is required");
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
    }

    /** In JSON a Money value is just a number, for example 352.50. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static Money fromJson(BigDecimal value) {
        return new Money(value);
    }

    @JsonValue
    @Override
    public BigDecimal amount() {
        return amount;
    }

    public static Money of(String value) {
        return new Money(new BigDecimal(value));
    }

    public static Money of(BigDecimal value) {
        return new Money(value);
    }

    /**
     * Like of(), but rejects values with more than two decimal places instead of rounding them.
     * Use it for amounts typed by a user.
     */
    public static Money ofExact(BigDecimal value) {
        if (value == null) {
            throw ApiException.badRequest("INVALID_AMOUNT", "The amount is required");
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw ApiException.badRequest("INVALID_AMOUNT", "The amount can have at most 2 decimal places");
        }
        return new Money(value);
    }

    public Money add(Money other) {
        return new Money(amount.add(other.amount));
    }

    public Money subtract(Money other) {
        return new Money(amount.subtract(other.amount));
    }

    public Money negate() {
        return new Money(amount.negate());
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isGreaterThan(Money other) {
        return compareTo(other) > 0;
    }

    public boolean isLessThan(Money other) {
        return compareTo(other) < 0;
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(other.amount);
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + CURRENCY;
    }
}
