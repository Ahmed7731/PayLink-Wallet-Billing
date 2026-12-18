package com.paylink.reconciliation;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.common.Money;
import com.paylink.reconciliation.api.SettlementRecordInput;
import com.paylink.reconciliation.application.SettlementFileParser;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SettlementFileParserTest {

    private SettlementFileParser parser;

    @BeforeEach
    void setUp() {
        parser = new SettlementFileParser();
    }

    @Test
    void parsesValidLinesWithHeaderBlankLinesAndCrlf() {
        String content = "billerReference,amount,status\r\n"
                + "EC-1,350.00,PAID\r\n"
                + "\r\n"
                + " EC-2 , 120.50 , PAID \r\n";

        List<SettlementRecordInput> records = parser.parse(content);

        assertEquals(2, records.size());
        assertEquals("EC-1", records.get(0).billerReference());
        assertEquals(Money.of("350.00"), records.get(0).amount());
        assertEquals("PAID", records.get(0).status());
        assertEquals("EC-2", records.get(1).billerReference());
        assertEquals(Money.of("120.50"), records.get(1).amount());
        assertEquals("PAID", records.get(1).status());
    }

    @Test
    void parsesWithoutHeaderAndIgnoresExtraColumns() {
        List<SettlementRecordInput> records =
                parser.parse("EC-1,350.00,PAID,extra,columns\nEC-2,10.00,REFUNDED");

        assertEquals(2, records.size());
        assertEquals("EC-1", records.get(0).billerReference());
        assertEquals("REFUNDED", records.get(1).status());
    }

    @Test
    void headerOnlyProducesNoRecords() {
        assertTrue(parser.parse("BILLERREFERENCE,amount,status").isEmpty());
    }

    @Test
    void blankOrNullContentIsRejected() {
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse(null));
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse(""));
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse("   \n  "));
    }

    @Test
    void aLineWithTooFewFieldsIsRejected() {
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse("EC-1,350.00"));
    }

    @Test
    void aLineWithAnEmptyFieldIsRejected() {
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse(",350.00,PAID"));
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse("EC-1,,PAID"));
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse("EC-1,350.00, "));
    }

    @Test
    void anInvalidAmountIsRejected() {
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse("EC-1,abc,PAID"));
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> parser.parse("EC-1,10.005,PAID"));
    }
}