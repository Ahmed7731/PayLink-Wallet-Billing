package com.paylink.common.config;

import com.paylink.common.ApiException;
import java.math.BigDecimal;
import java.util.Map;

/**
 * What each configuration key may contain. A new key in the table must be added here, otherwise an admin
 * cannot change it. The check returns the value in its normal written form, for example 5000 becomes 5000.00.
 */
public final class ConfigRules {

    private enum Kind { MONEY, RATE, POSITIVE_INT, INT_LIST }

    private static final Map<String, Kind> KINDS = Map.ofEntries(
            Map.entry("limit.daily.basic", Kind.MONEY),
            Map.entry("limit.daily.verified", Kind.MONEY),
            Map.entry("limit.single.min", Kind.MONEY),
            Map.entry("limit.single.max", Kind.MONEY),
            Map.entry("fee.fixed.amount", Kind.MONEY),
            Map.entry("fee.percent.min", Kind.MONEY),
            Map.entry("fee.tier.threshold", Kind.MONEY),
            Map.entry("fee.tier.low", Kind.MONEY),
            Map.entry("fee.tier.high", Kind.MONEY),
            Map.entry("fee.percent.rate", Kind.RATE),
            Map.entry("commission.rate", Kind.RATE),
            Map.entry("velocity.max_payments", Kind.POSITIVE_INT),
            Map.entry("velocity.window_seconds", Kind.POSITIVE_INT),
            Map.entry("velocity.block_minutes", Kind.POSITIVE_INT),
            Map.entry("biller.timeout_seconds", Kind.POSITIVE_INT),
            Map.entry("notification.max_retries", Kind.POSITIVE_INT),
            Map.entry("inquiry.validity_minutes", Kind.POSITIVE_INT),
            Map.entry("unknown.retry_minutes", Kind.INT_LIST));

    private ConfigRules() {
    }

    public static boolean isKnown(String key) {
        return KINDS.containsKey(key);
    }

    /** Returns the cleaned value or throws a 400 error that says what is wrong. */
    public static String validate(String key, String value) {
        Kind kind = KINDS.get(key);
        if (kind == null) {
            throw ApiException.notFound("CONFIG_KEY_UNKNOWN", "There is no configuration value named " + key);
        }
        if (value == null || value.isBlank()) {
            throw invalid(key, "the value is required");
        }
        String text = value.trim();
        try {
            return switch (kind) {
                case MONEY -> money(key, text);
                case RATE -> rate(key, text);
                case POSITIVE_INT -> String.valueOf(positiveInt(key, text));
                case INT_LIST -> intList(key, text);
                default -> throw new IllegalStateException("Unknown kind " + kind);
            };
        } catch (NumberFormatException e) {
            throw invalid(key, "\"" + text + "\" is not a valid number");
        }
    }

    private static String money(String key, String text) {
        BigDecimal number = new BigDecimal(text);
        if (number.stripTrailingZeros().scale() > 2) {
            throw invalid(key, "at most 2 decimal places are allowed");
        }
        if (number.signum() < 0) {
            throw invalid(key, "the amount cannot be negative");
        }
        if (key.startsWith("limit.") && number.signum() == 0) {
            throw invalid(key, "a limit must be greater than 0");
        }
        return number.setScale(2).toPlainString();
    }

    private static String rate(String key, String text) {
        BigDecimal number = new BigDecimal(text);
        if (number.stripTrailingZeros().scale() > 4) {
            throw invalid(key, "at most 4 decimal places are allowed");
        }
        if (number.signum() < 0 || number.compareTo(BigDecimal.ONE) > 0) {
            throw invalid(key, "a rate must be between 0 and 1 (for example 0.40 for 40%)");
        }
        return number.setScale(4).toPlainString();
    }

    private static int positiveInt(String key, String text) {
        int number = Integer.parseInt(text);
        if (number < 1 || number > 1_000_000) {
            throw invalid(key, "the value must be a whole number from 1 to 1000000");
        }
        return number;
    }

    private static String intList(String key, String text) {
        StringBuilder normal = new StringBuilder();
        for (String part : text.split(",")) {
            if (normal.length() > 0) {
                normal.append(',');
            }
            normal.append(positiveInt(key, part.trim()));
        }
        return normal.toString();
    }

    private static ApiException invalid(String key, String why) {
        return ApiException.badRequest("INVALID_CONFIG_VALUE", "Cannot set " + key + ": " + why);
    }
}
