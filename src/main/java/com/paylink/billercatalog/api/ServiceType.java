package com.paylink.billercatalog.api;

/**
 * The kind of bill a service sells. The fee defaults of section 2.6 of the brief depend on it, so a service
 * without a fee_rule row still gets the right fee.
 */
public enum ServiceType {
    ELECTRICITY,
    WATER,
    MOBILE,
    INTERNET
}
