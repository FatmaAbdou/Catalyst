package org.catalyst.model.admin;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CampaignDetails(String name, String description, int categoryId,
                              LocalDate startDate, LocalDate endDate, BigDecimal fundraisingTarget) {
    private static final BigDecimal MAX_TARGET = new BigDecimal("9999999999.99");

    public CampaignDetails {
        name = name == null ? "" : name.strip();
        description = description == null || description.isBlank() ? null : description.strip();
        if (name.isBlank() || name.length() > 200) {
            throw new IllegalArgumentException("Enter a campaign name between 1 and 200 characters.");
        }
        if (categoryId <= 0) {
            throw new IllegalArgumentException("Choose an assistance category.");
        }
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Enter a start date and an end date on or after it.");
        }
        if (fundraisingTarget != null && (fundraisingTarget.signum() < 0
                || fundraisingTarget.compareTo(MAX_TARGET) > 0 || fundraisingTarget.stripTrailingZeros().scale() > 2)) {
            throw new IllegalArgumentException("Enter a fundraising target from 0 to 9999999999.99 with up to two decimal places.");
        }
    }
}
