package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.biller.infrastructure.money.WireMoney;
import com.paylink.common.Money;
import org.junit.jupiter.api.Test;

class WireMoneyTest {

    @Test
    void toWireAlwaysUsesTwoDecimals() {
        assertEquals("0.00", WireMoney.toWire(Money.ZERO));
        assertEquals("350.00", WireMoney.toWire(Money.of("350")));
        assertEquals("-5.50", WireMoney.toWire(Money.of("-5.5")));
        assertEquals("1000000.00", WireMoney.toWire(Money.of("1000000")));
    }

    @Test
    void toWireRoundsHalfUpToTwoDecimals() {
        assertEquals("350.01", WireMoney.toWire(Money.of("350.005")));
        assertEquals("10.01", WireMoney.toWire(Money.of("10.005")));
        assertEquals("10.00", WireMoney.toWire(Money.of("10.004")));
    }

    @Test
    void fromWireParsesPlainAndDecimalStrings() {
        assertEquals(Money.of("120.00"), WireMoney.fromWire("120.00"));
        assertEquals(Money.of("120.00"), WireMoney.fromWire("120"));
        assertEquals(Money.of("0.00"), WireMoney.fromWire("0"));
        assertEquals(Money.of("-5.50"), WireMoney.fromWire("-5.50"));
        assertEquals(Money.of("12.50"), WireMoney.fromWire(" 12.50 "));
    }

    @Test
    void fromWireRejectsInvalidText() {
        assertThrows(RuntimeException.class, () -> WireMoney.fromWire("abc"));
        assertThrows(RuntimeException.class, () -> WireMoney.fromWire(""));
        assertThrows(RuntimeException.class, () -> WireMoney.fromWire("   "));
        assertThrows(RuntimeException.class, () -> WireMoney.fromWire(null));
    }
}