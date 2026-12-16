package com.paylink.billercatalog.application;

import com.paylink.billercatalog.domain.Biller;
import com.paylink.billercatalog.domain.BillerService;
import com.paylink.billercatalog.domain.ServiceField;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Storage of the biller catalog (tables biller, biller_service and biller_service_field).
 * The database version is the owner of these tables (ADR 0003); the in-memory version is for unit tests.
 */
public interface CatalogStore {

    /** Runs the work in one database transaction, so a change and its audit record are saved together. */
    <T> T inTransaction(Supplier<T> work);

    Optional<Biller> findBiller(long billerId);

    Optional<Biller> findBillerByCode(String code);

    List<Biller> listBillers(boolean activeOnly);

    Biller insertBiller(Biller biller);

    Biller updateBiller(Biller biller);

    Optional<BillerService> findService(long billerServiceId);

    List<BillerService> listServices(Long billerId, boolean activeOnly);

    BillerService insertService(BillerService service);

    BillerService updateService(BillerService service);

    /** The fields of a service, in the order the admin added them. */
    List<ServiceField> fieldsOf(long billerServiceId);

    /** Replaces every field of a service with the given list. */
    void replaceFields(long billerServiceId, List<ServiceField> fields);
}
