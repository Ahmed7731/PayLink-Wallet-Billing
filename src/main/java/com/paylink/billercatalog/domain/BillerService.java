package com.paylink.billercatalog.domain;

import com.paylink.billercatalog.api.ServiceType;
import com.paylink.common.Money;

/** One service of a biller. Stored in the table biller_service. */
public record BillerService(long id, long billerId, String name, ServiceType serviceType, Money minAmount,
                            Money maxAmount, boolean active) {
}
