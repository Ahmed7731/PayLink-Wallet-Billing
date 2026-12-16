package com.paylink.billercatalog.api;

/**
 * How the biller is called. The Biller Integration module picks its adapter with this value,
 * so a new protocol does not change the catalog, the fees or the payment module.
 */
public enum ProtocolType {
    REST_JSON,
    SOAP_XML,
    ASYNC_REST_JSON,
    CSV_BATCH
}
