package com.paylink.payment.api;

/** A refund of a completed payment is a request that support approves or declines (decision A-24, FR-27). */
public enum RefundStatus {
    PENDING,
    APPROVED,
    DECLINED
}
