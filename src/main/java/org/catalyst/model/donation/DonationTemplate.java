// DonationTemplate.java (replaces Donation.java)
package org.catalyst.model.donation;

import org.catalyst.model.receipt.BasicReceipt;
import org.catalyst.model.receipt.Receipt;
import org.catalyst.model.user.Donor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public abstract class DonationTemplate {
    public static final String CURRENCY = "EGP";

    private final String reference = "DON-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    private final LocalDate date = LocalDate.now();
    private final Donor donor;
    private boolean processed;

    protected DonationTemplate(Donor donor) {
        this.donor = donor;
    }

    /** Template method: the order of the steps is fixed. */
    public final Receipt processDonation() {
        if (processed) {
            throw new IllegalStateException("This donation has already been processed.");
        }
        validate();
        collectValue();
        processed = true;
        return generateReceipt();
    }

    protected abstract void validate();

    protected abstract void collectValue();

    protected Receipt generateReceipt() {
        return new BasicReceipt(this);
    }

    public abstract DonationType getType();

    /** Money given, or the estimated value of the items. */
    public abstract BigDecimal getValue();

    /** Lines printed on the receipt. */
    public abstract List<String> describe();

    public String getReference() {
        return reference;
    }

    public LocalDate getDate() {
        return date;
    }

    public Donor getDonor() {
        return donor;
    }
}