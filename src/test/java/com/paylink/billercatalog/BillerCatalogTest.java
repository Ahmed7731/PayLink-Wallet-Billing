package com.paylink.billercatalog;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.CreateBillerCommand;
import com.paylink.billercatalog.api.CreateServiceCommand;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceFieldInput;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.billercatalog.api.UpdateServiceCommand;
import com.paylink.common.Money;
import com.paylink.support.PaymentFixture;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * FR-6 and FR-7: the admin adds, edits and disables billers, services and fields; the customer sees the active
 * ones with the fields each service requires.
 */
class BillerCatalogTest {

    private PaymentFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new PaymentFixture();
    }

    @Test
    void anAdminAddsABillerWithAServiceAndItsFields() {
        BillerServiceView service = fixture.electricityService();

        assertEquals("Electricity", service.name());
        assertEquals(ServiceType.ELECTRICITY, service.serviceType());
        assertEquals(1, service.fields().size());
        assertEquals("meterNumber", service.fields().get(0).fieldName());
        assertTrue(service.fields().get(0).required());
        assertEquals(Money.of("5.00"), service.minAmount());
        assertEquals(Money.of("10000.00"), service.maxAmount());
    }

    @Test
    void everyChangeIsWrittenToTheAuditLog() {
        fixture.electricityService();

        assertTrue(fixture.audit.entries().stream().anyMatch(a -> a.action().equals("CREATE_BILLER")));
        assertTrue(fixture.audit.entries().stream().anyMatch(a -> a.action().equals("CREATE_BILLER_SERVICE")));
        assertTrue(fixture.audit.entries().stream().anyMatch(a -> a.entityType().equals("biller_service")));
    }

    @Test
    void customersSeeOnlyTheActiveBillers() {
        BillerServiceView service = fixture.electricityService();
        BillerView disabled = fixture.catalog.createBiller(new CreateBillerCommand("AQUACO", "AquaCo",
                ProtocolType.SOAP_XML), "admin1");
        fixture.catalog.setBillerActive(disabled.id(), false, "The contract ended", "admin1");

        List<BillerView> active = fixture.catalog.listBillers(true);

        assertEquals(1, active.size());
        assertEquals("ELECTROCO", active.get(0).code());
        assertEquals(service.billerId(), active.get(0).id());
        assertEquals(2, fixture.catalog.listBillers(false).size());
    }

    @Test
    void aDisabledBillerRefusesNewInquiriesAndPayments() {
        BillerServiceView service = fixture.electricityService();
        fixture.catalog.setBillerActive(service.billerId(), false, "Maintenance", "admin1");

        assertApiError(409, "SERVICE_NOT_AVAILABLE", () -> fixture.catalog.requireActiveService(service.id()));
    }

    @Test
    void aDisabledServiceRefusesNewInquiriesToo() {
        BillerServiceView service = fixture.electricityService();
        fixture.catalog.setServiceActive(service.id(), false, "Not sold any more", "admin1");

        assertApiError(409, "SERVICE_NOT_AVAILABLE", () -> fixture.catalog.requireActiveService(service.id()));
    }

    @Test
    void theMaximumOfAServiceCanBeChanged() {
        BillerServiceView service = fixture.electricityService();

        BillerServiceView changed = fixture.catalog.updateService(service.id(),
                new UpdateServiceCommand(null, null, Money.of("5000.00")), "admin1");

        assertEquals(Money.of("5000.00"), changed.maxAmount());
        assertEquals(Money.of("5.00"), changed.minAmount(), "the minimum stays when the change leaves it out");
    }

    @Test
    void aRequiredFieldMustBeGiven() {
        BillerServiceView service = fixture.electricityService();

        assertApiError(400, "FIELD_REQUIRED",
                () -> fixture.catalog.validateInputs(service.id(), Map.of()));
        assertApiError(400, "FIELD_REQUIRED",
                () -> fixture.catalog.validateInputs(service.id(), Map.of("meterNumber", " ")));
    }

    @Test
    void aFieldMustMatchItsFormat() {
        BillerServiceView service = fixture.electricityService();

        assertApiError(400, "FIELD_FORMAT",
                () -> fixture.catalog.validateInputs(service.id(), Map.of("meterNumber", "12")));
        assertEquals("meterNumber=12345678",
                fixture.catalog.validateInputs(service.id(), Map.of("meterNumber", "12345678")));
    }

    @Test
    void aFieldTheServiceDoesNotHaveIsRefused() {
        BillerServiceView service = fixture.electricityService();

        assertApiError(400, "FIELD_UNKNOWN", () -> fixture.catalog.validateInputs(service.id(),
                Map.of("meterNumber", "12345678", "nickname", "home")));
    }

    @Test
    void aBillerCodeCanOnlyBeUsedOnce() {
        fixture.electricityService();

        assertApiError(409, "BILLER_CODE_EXISTS", () -> fixture.catalog.createBiller(
                new CreateBillerCommand("ELECTROCO", "Another", ProtocolType.REST_JSON), "admin1"));
    }

    @Test
    void theCatalogRefusesWhatItCannotStore() {
        assertApiError(400, "INVALID_BILLER_CODE", () -> fixture.catalog.createBiller(
                new CreateBillerCommand("electro co", "ElectroCo", ProtocolType.REST_JSON), "admin1"));
        assertApiError(400, "INVALID_PROTOCOL", () -> fixture.catalog.createBiller(
                new CreateBillerCommand("ELECTROCO", "ElectroCo", null), "admin1"));
        assertApiError(404, "BILLER_NOT_FOUND", () -> fixture.catalog.getBiller(999));
    }

    @Test
    void aServiceRangeMustMakeSense() {
        BillerView biller = fixture.catalog.createBiller(new CreateBillerCommand("ELECTROCO", "ElectroCo",
                ProtocolType.REST_JSON), "admin1");

        assertApiError(400, "INVALID_RANGE", () -> fixture.catalog.addService(biller.id(),
                new CreateServiceCommand("Electricity", ServiceType.ELECTRICITY, Money.of("100.00"),
                        Money.of("10.00"), List.of()), "admin1"));
        assertApiError(400, "RANGE_REQUIRED", () -> fixture.catalog.addService(biller.id(),
                new CreateServiceCommand("Electricity", ServiceType.ELECTRICITY, null, Money.of("10.00"),
                        List.of()), "admin1"));
    }

    @Test
    void aFieldFormatMustBeARegularExpression() {
        BillerView biller = fixture.catalog.createBiller(new CreateBillerCommand("ELECTROCO", "ElectroCo",
                ProtocolType.REST_JSON), "admin1");

        assertApiError(400, "INVALID_FIELD_FORMAT", () -> fixture.catalog.addService(biller.id(),
                new CreateServiceCommand("Electricity", ServiceType.ELECTRICITY, Money.of("5.00"),
                        Money.of("10.00"), List.of(new ServiceFieldInput("meterNumber", "Meter", "([0-9", true))),
                "admin1"));
    }

    @Test
    void aDuplicateFieldNameIsRefused() {
        BillerView biller = fixture.catalog.createBiller(new CreateBillerCommand("ELECTROCO", "ElectroCo",
                ProtocolType.REST_JSON), "admin1");

        assertApiError(400, "DUPLICATE_FIELD", () -> fixture.catalog.addService(biller.id(),
                new CreateServiceCommand("Electricity", ServiceType.ELECTRICITY, Money.of("5.00"),
                        Money.of("10.00"), List.of(new ServiceFieldInput("meterNumber", "Meter", null, true),
                                new ServiceFieldInput("meterNumber", "Meter again", null, false))), "admin1"));
    }

    @Test
    void aDisabledBillerIsStillVisibleToTheAdmin() {
        BillerServiceView service = fixture.electricityService();
        fixture.catalog.setBillerActive(service.billerId(), false, "Maintenance", "admin1");

        BillerView biller = fixture.catalog.getBiller(service.billerId());

        assertFalse(biller.active());
        assertEquals(1, biller.services().size());
    }

    @Test
    void aDisableNeedsAReason() {
        BillerServiceView service = fixture.electricityService();

        assertThrows(Exception.class,
                () -> fixture.catalog.setBillerActive(service.billerId(), false, " ", "admin1"));
    }
}
