package com.paylink.reconciliation.infrastructure.broker;

import com.paylink.common.events.SettlementFileReceived;
import com.paylink.reconciliation.ReconciliationConfiguration;
import com.paylink.reconciliation.api.ReconciliationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Receives SettlementFileReceived from RabbitMQ and runs reconciliation (FR-26, ADR 0004). */
@Component
public class ReconciliationRabbitListener {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationRabbitListener.class);

    private final ReconciliationService reconciliationService;

    public ReconciliationRabbitListener(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @RabbitListener(queues = ReconciliationConfiguration.RECONCILIATION_QUEUE)
    public void onSettlementFileReceived(SettlementFileReceived event) {
        log.info("Reconciling settlement file {} (biller {}, date {})",
                event.settlementFileId(), event.billerId(), event.businessDate());
        reconciliationService.reconcile(event.settlementFileId());
    }
}