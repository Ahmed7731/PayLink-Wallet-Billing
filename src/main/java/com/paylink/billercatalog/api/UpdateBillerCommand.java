package com.paylink.billercatalog.api;

/** An admin changes the name or the protocol of a biller. The code never changes. */
public record UpdateBillerCommand(String name, ProtocolType protocolType) {
}
