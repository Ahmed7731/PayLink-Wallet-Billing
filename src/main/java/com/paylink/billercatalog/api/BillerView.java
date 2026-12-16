package com.paylink.billercatalog.api;

import java.util.List;

/** A biller with its services. A disabled biller is not shown to customers (FR-6, FR-7). */
public record BillerView(long id, String code, String name, ProtocolType protocolType, boolean active,
                         List<BillerServiceView> services) {
}
