package com.paylink.reconciliation.application;

import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.reconciliation.api.SettlementRecordInput;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Parses a biller settlement file (CSV lines: billerReference,amount,status). */
public class SettlementFileParser {

    public List<SettlementRecordInput> parse(String content) {
        if (content == null || content.isBlank()) {
            throw ApiException.badRequest("INVALID_SETTLEMENT_FILE", "The settlement file is empty");
        }
        List<SettlementRecordInput> result = new ArrayList<>();
        String[] lines = content.split("\\r?\\n");
        int lineNumber = 0;
        for (String raw : lines) {
            lineNumber++;
            String line = raw.trim();
            if (line.isBlank()) {
                continue;
            }
            if (lineNumber == 1 && line.toLowerCase().startsWith("billerreference")) {
                continue;
            }
            String[] parts = line.split(",", -1);
            if (parts.length < 3) {
                throw ApiException.badRequest("INVALID_SETTLEMENT_FILE",
                        "Line " + lineNumber + " must have billerReference,amount,status");
            }
            String reference = parts[0].trim();
            String amountText = parts[1].trim();
            String status = parts[2].trim();
            if (reference.isBlank() || amountText.isBlank() || status.isBlank()) {
                throw ApiException.badRequest("INVALID_SETTLEMENT_FILE",
                        "Line " + lineNumber + " has an empty field");
            }
            Money amount;
            try {
                amount = Money.ofExact(new BigDecimal(amountText));
            } catch (RuntimeException e) {
                throw ApiException.badRequest("INVALID_SETTLEMENT_FILE",
                        "Line " + lineNumber + " has an invalid amount: " + amountText);
            }
            result.add(new SettlementRecordInput(reference, amount, status));
        }
        return result;
    }
}