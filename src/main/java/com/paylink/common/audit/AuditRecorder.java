package com.paylink.common.audit;

/**
 * Writes one audit record: who did what, to which row, and why (FR-25).
 * Call it in the same database transaction as the change it describes.
 * For a ledger entry use entityType "ledger_entry" and the entry id as entityId.
 */
public interface AuditRecorder {

    void record(String actorType, String actorId, String action, String entityType, String entityId, String reason);
}
