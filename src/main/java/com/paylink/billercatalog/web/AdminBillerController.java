package com.paylink.billercatalog.web;

import com.paylink.billercatalog.api.BillerCatalogService;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.CreateBillerCommand;
import com.paylink.billercatalog.api.CreateServiceCommand;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceFieldInput;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.billercatalog.api.UpdateBillerCommand;
import com.paylink.billercatalog.api.UpdateServiceCommand;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin side of the catalog (FR-6): add, edit and disable billers, services and their fields.
 * Every change is written to the audit log with the actor of the X-Actor header.
 *
 * The X-Role header stands in for the authentication that the requirements leave open (section 3.2): only ADMIN
 * may change the catalog, so a customer gets a 403 (FR-6 scenario 4).
 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Biller catalog (admin)", description = "Add, edit and disable billers, services and fields (FR-6)")
public class AdminBillerController {

    /** Body of a new or changed biller. The code of an existing biller never changes. */
    public record BillerRequest(String code, String name, ProtocolType protocolType) {
    }

    /** Body of a new service, with the fields it requires. */
    public record ServiceRequest(String name, ServiceType serviceType, BigDecimal minAmount, BigDecimal maxAmount,
                                 List<ServiceFieldInput> fields) {
    }

    /** Body of a changed service. A null value keeps the current one. */
    public record ServiceUpdateRequest(String name, BigDecimal minAmount, BigDecimal maxAmount) {
    }

    /** Body of the enable and disable calls. */
    public record ActiveRequest(boolean active, String reason) {
    }

    private final BillerCatalogService catalog;

    public AdminBillerController(BillerCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/billers")
    @Operation(summary = "Every biller, including the disabled ones")
    public List<BillerView> billers() {
        return catalog.listBillers(false);
    }

    @GetMapping("/biller-services")
    @Operation(summary = "Every service, or the services of one biller")
    public List<BillerServiceView> services(@RequestParam(value = "billerId", required = false) Long billerId) {
        return catalog.listServices(billerId, false);
    }

    @PostMapping("/billers")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a biller")
    public BillerView createBiller(@RequestBody BillerRequest request,
                                   @RequestHeader(value = "X-Actor", defaultValue = "api") String actor,
                                   @RequestHeader(value = "X-Role", defaultValue = "CUSTOMER") String role) {
        requireAdmin(role);
        return catalog.createBiller(new CreateBillerCommand(request.code(), request.name(),
                request.protocolType()), actor);
    }

    @PutMapping("/billers/{billerId}")
    @Operation(summary = "Change the name or the protocol of a biller")
    public BillerView updateBiller(@PathVariable("billerId") long billerId, @RequestBody BillerRequest request,
                                   @RequestHeader(value = "X-Actor", defaultValue = "api") String actor,
                                   @RequestHeader(value = "X-Role", defaultValue = "CUSTOMER") String role) {
        requireAdmin(role);
        return catalog.updateBiller(billerId, new UpdateBillerCommand(request.name(), request.protocolType()), actor);
    }

    @PostMapping("/billers/{billerId}/enable")
    @Operation(summary = "Enable a biller")
    public BillerView enableBiller(@PathVariable("billerId") long billerId, @RequestBody ActiveRequest request,
                                   @RequestHeader(value = "X-Actor", defaultValue = "api") String actor,
                                   @RequestHeader(value = "X-Role", defaultValue = "CUSTOMER") String role) {
        requireAdmin(role);
        return catalog.setBillerActive(billerId, true, request.reason(), actor);
    }

    @PostMapping("/billers/{billerId}/disable")
    @Operation(summary = "Disable a biller: customers no longer see it and new inquiries are refused")
    public BillerView disableBiller(@PathVariable("billerId") long billerId, @RequestBody ActiveRequest request,
                                    @RequestHeader(value = "X-Actor", defaultValue = "api") String actor,
                                    @RequestHeader(value = "X-Role", defaultValue = "CUSTOMER") String role) {
        requireAdmin(role);
        return catalog.setBillerActive(billerId, false, request.reason(), actor);
    }

    @PostMapping("/billers/{billerId}/services")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a service with its amount range and required fields")
    public BillerServiceView createService(@PathVariable("billerId") long billerId,
                                           @RequestBody ServiceRequest request,
                                           @RequestHeader(value = "X-Actor", defaultValue = "api") String actor,
                                           @RequestHeader(value = "X-Role", defaultValue = "CUSTOMER") String role) {
        requireAdmin(role);
        return catalog.addService(billerId, new CreateServiceCommand(request.name(), request.serviceType(),
                Money.ofExact(request.minAmount()), Money.ofExact(request.maxAmount()), request.fields()), actor);
    }

    @PutMapping("/biller-services/{billerServiceId}")
    @Operation(summary = "Change a service: its name and its amount range")
    public BillerServiceView updateService(@PathVariable("billerServiceId") long billerServiceId,
                                           @RequestBody ServiceUpdateRequest request,
                                           @RequestHeader(value = "X-Actor", defaultValue = "api") String actor,
                                           @RequestHeader(value = "X-Role", defaultValue = "CUSTOMER") String role) {
        requireAdmin(role);
        Money min = request.minAmount() == null ? null : Money.ofExact(request.minAmount());
        Money max = request.maxAmount() == null ? null : Money.ofExact(request.maxAmount());
        return catalog.updateService(billerServiceId, new UpdateServiceCommand(request.name(), min, max), actor);
    }

    @PostMapping("/biller-services/{billerServiceId}/enable")
    @Operation(summary = "Enable a service")
    public BillerServiceView enableService(@PathVariable("billerServiceId") long billerServiceId,
                                           @RequestBody ActiveRequest request,
                                           @RequestHeader(value = "X-Actor", defaultValue = "api") String actor,
                                           @RequestHeader(value = "X-Role", defaultValue = "CUSTOMER") String role) {
        requireAdmin(role);
        return catalog.setServiceActive(billerServiceId, true, request.reason(), actor);
    }

    @PostMapping("/biller-services/{billerServiceId}/disable")
    @Operation(summary = "Disable a service: new inquiries and payments for it are refused")
    public BillerServiceView disableService(@PathVariable("billerServiceId") long billerServiceId,
                                            @RequestBody ActiveRequest request,
                                            @RequestHeader(value = "X-Actor", defaultValue = "api") String actor,
                                            @RequestHeader(value = "X-Role", defaultValue = "CUSTOMER") String role) {
        requireAdmin(role);
        return catalog.setServiceActive(billerServiceId, false, request.reason(), actor);
    }

    private static void requireAdmin(String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ApiException(403, "FORBIDDEN", "Only an admin can change the biller catalog");
        }
    }
}
