package com.paylink.fees.domain;

import java.time.LocalDate;

/** A free-fee period for one biller. Stored in the table promotion. Both dates are included (decision A-18). */
public record Promotion(long id, long billerId, LocalDate startDate, LocalDate endDate, boolean active) {
}
