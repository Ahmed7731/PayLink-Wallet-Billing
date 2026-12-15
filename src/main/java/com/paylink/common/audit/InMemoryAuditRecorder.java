package com.paylink.common.audit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Keeps audit records in a list. For unit tests only: it is not a Spring bean.
 */
public class InMemoryAuditRecorder implements AuditRecorder {

    /** One audit record. */
    public record Entry(String actorType, String actorId, String action, String entityType, String entityId,
                        String reason) {
    }

    private final List<Entry> entries = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void record(String actorType, String actorId, String action, String entityType, String entityId,
                       String reason) {
        entries.add(new Entry(actorType, actorId, action, entityType, entityId, reason));
    }

    public List<Entry> entries() {
        synchronized (entries) {
            return new ArrayList<>(entries);
        }
    }
}
