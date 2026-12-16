package com.paylink.payment.application;

/**
 * The answer of a biller to a payment or to a status query. billerReference is the reference of the biller itself,
 * which is what a status query must use (decision D-08). reason is written for the customer.
 */
public record BillerAnswer(BillerOutcome outcome, String billerReference, String reason) {
}
