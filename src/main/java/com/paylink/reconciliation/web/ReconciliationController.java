package com.paylink.reconciliation.web;

import com.paylink.reconciliation.api.IngestSettlementFileCommand;
import com.paylink.reconciliation.api.ReconciliationDifferenceView;
import com.paylink.reconciliation.api.ReconciliationReport;
import com.paylink.reconciliation.api.ReconciliationService;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.api.SettlementFileView;
import com.paylink.reconciliation.api.SettlementRecordInput;
import com.paylink.reconciliation.application.SettlementFileParser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Settlement files and reconciliation reports (FR-26, A-33, A-38, hard case 7).
 * Ingestion stores the file and publishes SettlementFileReceived; the broker delivers it to the reconciler.
 */
@RestController
@RequestMapping("/api/reconciliation")
@Tag(name = "Reconciliation", description = "Settlement files, comparison and difference report (FR-26)")
public class ReconciliationController {

    /** Body for ingesting a settlement file (CSV content: billerReference,amount,status per line). */
    public record IngestRequest(long billerId, LocalDate businessDate, String fileName, String content) {
    }

    /** Body for a support decision on one difference. */
    public record ReviewRequest(ReviewStatus decision, Long staffUserId, String reason) {
    }

    private final ReconciliationService reconciliationService;
    private final SettlementFileParser parser;

    public ReconciliationController(ReconciliationService reconciliationService,
                                    SettlementFileParser parser) {
        this.reconciliationService = reconciliationService;
        this.parser = parser;
    }

    @PostMapping("/settlement-files")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Store a settlement file and publish SettlementFileReceived to the broker")
    public SettlementFileView ingest(@RequestBody IngestRequest request) {
        List<SettlementRecordInput> records = parser.parse(request.content());
        return reconciliationService.ingest(new IngestSettlementFileCommand(
                request.billerId(), request.businessDate(), request.fileName(), records));
    }

    @PostMapping("/settlement-files/{fileId}/process")
    @Operation(summary = "Run reconciliation manually for a stored file (if the broker is down)")
    public ReconciliationReport process(@PathVariable("fileId") long fileId) {
        return reconciliationService.reconcile(fileId);
    }

    @GetMapping("/settlement-files/{fileId}/report")
    @Operation(summary = "Last reconciliation report for a stored settlement file")
    public ReconciliationReport report(@PathVariable("fileId") long fileId) {
        return reconciliationService.getReport(fileId);
    }

    @GetMapping("/differences")
    @Operation(summary = "Differences for support; optional filter by review status")
    public List<ReconciliationDifferenceView> differences(
            @RequestParam(value = "status", required = false) ReviewStatus status) {
        return reconciliationService.listDifferences(status);
    }

    @PostMapping("/differences/{differenceId}/review")
    @Operation(summary = "Support marks a difference as REVIEWED or DISMISSED")
    public ReconciliationDifferenceView review(
            @PathVariable("differenceId") long differenceId,
            @RequestBody ReviewRequest request,
            @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        return reconciliationService.decideDifference(
                differenceId, request.decision(), request.staffUserId(), request.reason(), actor);
    }
}