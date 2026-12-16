package com.paylink.billercatalog.api;

import java.util.List;
import java.util.Map;

/**
 * Public interface of the biller catalog (FR-6, FR-7). Only an admin changes the catalog; customers read it and
 * the payment module asks for the service it is about to pay.
 *
 * Every change is written with an audit record in the same database transaction.
 */
public interface BillerCatalogService {

    BillerView createBiller(CreateBillerCommand command, String actor);

    BillerView updateBiller(long billerId, UpdateBillerCommand command, String actor);

    /** Enables or disables a biller. A disabled biller is hidden and refused for new inquiries (FR-6 scenario 3). */
    BillerView setBillerActive(long billerId, boolean active, String reason, String actor);

    /** Active billers only for a customer; every biller for an admin. Services are grouped under their biller. */
    List<BillerView> listBillers(boolean activeOnly);

    BillerView getBiller(long billerId);

    BillerServiceView addService(long billerId, CreateServiceCommand command, String actor);

    BillerServiceView updateService(long billerServiceId, UpdateServiceCommand command, String actor);

    BillerServiceView setServiceActive(long billerServiceId, boolean active, String reason, String actor);

    List<BillerServiceView> listServices(Long billerId, boolean activeOnly);

    BillerServiceView getService(long billerServiceId);

    /**
     * The service a new inquiry or payment uses. Throws a 409 when the biller or the service is disabled, so
     * "service not available" is the reason the customer sees (FR-6 scenario 3).
     */
    BillerServiceView requireActiveService(long billerServiceId);

    /**
     * Checks the values the customer typed against the configured fields and returns them as one string, the form
     * the column bill_inquiry.input_values stores. Throws a 400 with the field name when one is missing or wrong.
     */
    String validateInputs(long billerServiceId, Map<String, String> inputs);
}
