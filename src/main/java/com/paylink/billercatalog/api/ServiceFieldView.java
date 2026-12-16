package com.paylink.billercatalog.api;

/**
 * One input a customer must give for a service, for example the meter number (FR-7).
 * format is a regular expression the value must match, or null when the value is free text.
 */
public record ServiceFieldView(String fieldName, String label, String format, boolean required) {
}
