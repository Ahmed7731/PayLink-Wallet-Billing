package com.paylink.billercatalog.domain;

import com.paylink.billercatalog.api.ProtocolType;

/** A biller of the catalog. Stored in the table biller. */
public record Biller(long id, String code, String name, ProtocolType protocolType, boolean active) {
}
