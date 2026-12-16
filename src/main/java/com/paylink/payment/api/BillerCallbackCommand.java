package com.paylink.payment.api;

/**
 * A late answer of a biller that answers asynchronously, for example TopUpNet (FR-14).
 * outcome is CONFIRMED or REFUSED. eventId identifies the callback, so a repeated callback is ignored.
 */
public record BillerCallbackCommand(String billerReference, String eventId, String outcome, String reason) {
}
