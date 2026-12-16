package com.paylink.billercatalog.api;

import com.paylink.common.Money;
import java.util.List;

/** An admin adds a service, its amount range and the fields it requires (FR-6 scenario 1). */
public record CreateServiceCommand(String name, ServiceType serviceType, Money minAmount, Money maxAmount,
                                   List<ServiceFieldInput> fields) {
}
