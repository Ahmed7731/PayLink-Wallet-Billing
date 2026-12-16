package com.paylink.billercatalog.domain;

/** An input of a service. Stored in the table biller_service_field (decision A-12). */
public record ServiceField(long id, long billerServiceId, String fieldName, String label, String format,
                           boolean required) {
}
