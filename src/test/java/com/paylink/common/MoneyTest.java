package com.paylink.common;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void amountsAlwaysHaveTwoDecimals() {
        assertEquals("350.00", Money.of("350").amount().toPlainString());
        assertEquals("352.50", Money.of("350.5").add(Money.of("2")).amount().toPlainString());
    }

    @Test
    void sameValueIsEqualWhateverTheInput() {
        assertEquals(Money.of("2.5"), Money.of("2.50"));
        assertEquals(Money.of(new BigDecimal("2.500")), Money.of("2.5"));
    }

    @Test
    void arithmeticIsExact() {
        Money total = Money.of("0.10").add(Money.of("0.20"));
        assertEquals(Money.of("0.30"), total);
        assertEquals(Money.of("47.50"), Money.of("400.00").subtract(Money.of("352.50")));
    }

    @Test
    void comparisonsWork() {
        assertTrue(Money.of("5.00").isLessThan(Money.of("5.01")));
        assertTrue(Money.of("10000.01").isGreaterThan(Money.of("10000.00")));
        assertTrue(Money.ZERO.isZero());
        assertTrue(Money.of("1").isPositive());
        assertTrue(Money.of("1").negate().isNegative());
        assertFalse(Money.ZERO.isPositive());
    }

    @Test
    void ofExactRejectsMoreThanTwoDecimals() {
        assertApiError(400, "INVALID_AMOUNT", () -> Money.ofExact(new BigDecimal("10.005")));
        assertApiError(400, "INVALID_AMOUNT", () -> Money.ofExact(null));
        assertEquals(Money.of("10.50"), Money.ofExact(new BigDecimal("10.500")));
    }

    @Test
    void textShowsTheCurrency() {
        assertEquals("352.50 EGP", Money.of("352.5").toString());
    }
}
