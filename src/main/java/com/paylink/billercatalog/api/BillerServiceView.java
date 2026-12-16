package com.paylink.billercatalog.api;

import com.paylink.common.Money;
import java.util.List;

/**
 * One service of a biller, with the fields it requires and the amount range it accepts (FR-6, FR-7).
 */
public record BillerServiceView(long id, long billerId, String billerCode, String billerName, String name,
                                ServiceType serviceType, Money minAmount, Money maxAmount, boolean active,
                                List<ServiceFieldView> fields) {
}
