package com.paylink.billercatalog.web;

import com.paylink.billercatalog.api.BillerCatalogService;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What a customer may see of the catalog: the active billers with their services, and the fields and amount range
 * of one service before an inquiry (FR-7). Disabled billers and services are not shown.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Biller catalog", description = "Billers, services and the fields each service requires (FR-7)")
public class BillerCatalogController {

    private final BillerCatalogService catalog;

    public BillerCatalogController(BillerCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/billers")
    @Operation(summary = "The active billers with their active services and fields")
    public List<BillerView> billers() {
        return catalog.listBillers(true).stream()
                .map(b -> new BillerView(b.id(), b.code(), b.name(), b.protocolType(), b.active(),
                        b.services().stream().filter(BillerServiceView::active).toList()))
                .toList();
    }

    @GetMapping("/billers/{billerId}")
    @Operation(summary = "One biller with its services")
    public BillerView biller(@PathVariable("billerId") long billerId) {
        return catalog.getBiller(billerId);
    }

    @GetMapping("/biller-services/{billerServiceId}")
    @Operation(summary = "One service: the fields it requires and its minimum and maximum amount")
    public BillerServiceView service(@PathVariable("billerServiceId") long billerServiceId) {
        return catalog.getService(billerServiceId);
    }
}
