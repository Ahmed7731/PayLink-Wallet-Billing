package com.paylink.billercatalog.api;

/** An admin adds a biller (FR-6 scenario 1). */
public record CreateBillerCommand(String code, String name, ProtocolType protocolType) {
}
