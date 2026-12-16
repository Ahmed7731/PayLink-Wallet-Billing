package com.paylink.fees.web;

import com.paylink.common.Money;
import com.paylink.fees.api.FeeQuote;
import com.paylink.fees.api.FeeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The fee of one amount before an inquiry or a payment. It moves no money and saves nothing, and it reads the
 * configuration on every call, so an admin change is visible at once (FR-16, NFR-7).
 */
@RestController
@RequestMapping("/api/fee-quotes")
@Tag(name = "Fees", description = "The service fee of a bill (FR-16)")
public class FeeQuoteController {

    /** Body of a quote. billerServiceId is the service whose fee rule is used. */
    public record QuoteRequest(long billerId, long billerServiceId, BigDecimal billAmount) {
    }

    private final FeeService fees;
    private final com.paylink.billercatalog.api.BillerCatalogService catalog;

    public FeeQuoteController(FeeService fees, com.paylink.billercatalog.api.BillerCatalogService catalog) {
        this.fees = fees;
        this.catalog = catalog;
    }

    @PostMapping
    @Operation(summary = "The bill, the fee and the total for one amount")
    public FeeQuote quote(@RequestBody QuoteRequest request) {
        var service = catalog.getService(request.billerServiceId());
        return fees.quote(request.billerId(), request.billerServiceId(), service.serviceType(),
                Money.ofExact(request.billAmount()));
    }
}
