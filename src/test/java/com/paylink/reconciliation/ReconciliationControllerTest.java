package com.paylink.reconciliation;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.common.Money;
import com.paylink.reconciliation.api.IngestSettlementFileCommand;
import com.paylink.reconciliation.api.ReconciliationDifferenceView;
import com.paylink.reconciliation.api.ReconciliationReport;
import com.paylink.reconciliation.api.ReconciliationService;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.api.SettlementFileView;
import com.paylink.reconciliation.application.SettlementFileParser;
import com.paylink.reconciliation.web.ReconciliationController;
import com.paylink.reconciliation.web.ReconciliationController.IngestRequest;
import com.paylink.reconciliation.web.ReconciliationController.ReviewRequest;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ReconciliationControllerTest {

    private ReconciliationService service;
    private ReconciliationController controller;

    @BeforeEach
    void setUp() {
        service = mock(ReconciliationService.class);
        controller = new ReconciliationController(service, new SettlementFileParser());
    }

    @Test
    void ingestParsesTheCsvAndDelegatesToTheService() {
        SettlementFileView view = mock(SettlementFileView.class);
        when(service.ingest(any())).thenReturn(view);

        SettlementFileView result = controller.ingest(new IngestRequest(
                1L, LocalDate.of(2026, 12, 15), "electroco.csv",
                "billerReference,amount,status\nEC-1,350.00,PAID\nEC-2,120.50,PAID"));

        assertSame(view, result);
        ArgumentCaptor<IngestSettlementFileCommand> captor =
                ArgumentCaptor.forClass(IngestSettlementFileCommand.class);
        verify(service).ingest(captor.capture());
        IngestSettlementFileCommand command = captor.getValue();
        assertEquals(1L, command.billerId());
        assertEquals(LocalDate.of(2026, 12, 15), command.businessDate());
        assertEquals("electroco.csv", command.fileName());
        assertEquals(2, command.records().size());
        assertEquals("EC-1", command.records().get(0).billerReference());
        assertEquals(Money.of("350.00"), command.records().get(0).amount());
        assertEquals("PAID", command.records().get(0).status());
    }

    @Test
    void ingestWithAnInvalidCsvFailsBeforeCallingTheService() {
        assertApiError(400, "INVALID_SETTLEMENT_FILE", () -> controller.ingest(
                new IngestRequest(1L, LocalDate.of(2026, 12, 15), "bad.csv", "not-a-csv-line")));

        verifyNoInteractions(service);
    }

    @Test
    void processDelegatesToReconcile() {
        ReconciliationReport report = mock(ReconciliationReport.class);
        when(service.reconcile(5L)).thenReturn(report);

        assertSame(report, controller.process(5L));
        verify(service).reconcile(5L);
    }

    @Test
    void reportDelegatesToGetReport() {
        ReconciliationReport report = mock(ReconciliationReport.class);
        when(service.getReport(7L)).thenReturn(report);

        assertSame(report, controller.report(7L));
        verify(service).getReport(7L);
    }

    @Test
    void differencesPassesTheOptionalStatusFilter() {
        ReconciliationDifferenceView difference = mock(ReconciliationDifferenceView.class);
        when(service.listDifferences(ReviewStatus.OPEN)).thenReturn(List.of(difference));

        List<ReconciliationDifferenceView> filtered = controller.differences(ReviewStatus.OPEN);
        assertEquals(List.of(difference), filtered);
        verify(service).listDifferences(ReviewStatus.OPEN);

        controller.differences(null);
        verify(service).listDifferences(null);
    }

    @Test
    void reviewDelegatesWithTheActorFromTheHeader() {
        ReconciliationDifferenceView decided = mock(ReconciliationDifferenceView.class);
        when(service.decideDifference(3L, ReviewStatus.REVIEWED, 1L, "Checked", "support1"))
                .thenReturn(decided);

        ReconciliationDifferenceView result = controller.review(
                3L, new ReviewRequest(ReviewStatus.REVIEWED, 1L, "Checked"), "support1");

        assertSame(decided, result);
        verify(service).decideDifference(3L, ReviewStatus.REVIEWED, 1L, "Checked", "support1");
    }

    @Test
    void reviewAllowsNullStaffUserAndReason() {
        ReconciliationDifferenceView decided = mock(ReconciliationDifferenceView.class);
        when(service.decideDifference(4L, ReviewStatus.DISMISSED, null, null, "api"))
                .thenReturn(decided);

        ReconciliationDifferenceView result = controller.review(
                4L, new ReviewRequest(ReviewStatus.DISMISSED, null, null), "api");

        assertSame(decided, result);
        verify(service).decideDifference(4L, ReviewStatus.DISMISSED, null, null, "api");
    }
}