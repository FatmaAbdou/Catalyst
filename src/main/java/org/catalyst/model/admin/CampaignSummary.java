package org.catalyst.model.admin;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CampaignSummary(int id, String name, String description, int categoryId,
                              String categoryName, LocalDate startDate, LocalDate endDate,
                              BigDecimal fundraisingTarget, CampaignStatus status) {
}
