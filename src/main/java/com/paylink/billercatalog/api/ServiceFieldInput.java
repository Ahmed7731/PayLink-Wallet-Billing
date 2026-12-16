package com.paylink.billercatalog.api;

/** A field the admin adds to a service. format is a regular expression, or null for free text. */
public record ServiceFieldInput(String fieldName, String label, String format, boolean required) {
}
