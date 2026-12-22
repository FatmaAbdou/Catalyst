// InKindDonation.java
package org.catalyst.model.donation;

import org.catalyst.model.user.Donor;

import java.math.BigDecimal;
import java.util.List;

public final class InKindDonation extends DonationTemplate {
    private final List<String> items;
    private final BigDecimal estimatedValue;

    public InKindDonation(Donor donor, List<String> items, BigDecimal estimatedValue) {
        super(donor);
        this.items = items == null ? List.of() : List.copyOf(items);
        this.estimatedValue = estimatedValue;
    }

    @Override
    protected void validate() {
        if (items.isEmpty() || String.join(", ", items).length() > 1000) {
            throw new IllegalArgumentException("List the items (up to 1000 characters).");
        }
        if (estimatedValue == null || estimatedValue.signum() <= 0) {
            throw new IllegalArgumentException("Enter an estimated value greater than zero.");
        }
    }

    /** Goods are not paid for; they are only recorded. */
    @Override
    protected void collectValue() {
    }

    @Override
    public DonationType getType() {
        return DonationType.IN_KIND;
    }

    @Override
    public BigDecimal getValue() {
        return estimatedValue;
    }

    @Override
    public List<String> describe() {
        return List.of(
                "Items: " + String.join(", ", items),
                "Estimated value: " + CURRENCY + " " + estimatedValue.toPlainString());
    }

    public List<String> getItems() {
        return items;
    }
}