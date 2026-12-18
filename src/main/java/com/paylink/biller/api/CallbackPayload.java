package com.paylink.biller.api;

/**
 * Incoming callback from an async biller (TopUpNet, FR-14).
 * eventId is required and unique per callback event (matches biller_callback_event.event_id in V6).
 * secretHeader carries the X-Mock-Secret header value for verification (A5).
 */
public record CallbackPayload(
        String eventId,
        String billerReference,
        String paymentReference,
        String outcome,
        String reason,
        String secretHeader
) {
    public CallbackPayload {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("eventId is required");
        }
        if (billerReference == null || billerReference.isBlank()) {
            throw new IllegalArgumentException("billerReference is required");
        }
    }
}