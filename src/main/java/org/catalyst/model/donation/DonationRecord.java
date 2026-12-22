package org.catalyst.model.donation;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One saved donation, as shown in the history tab. */
public record DonationRecord(
        String reference, LocalDate date, DonationType type,
        int donorId, String donorName, String email, String contact, String organization,
        BigDecimal amount, String method, String items, String receipt) {

    public String details() {
        return type == DonationType.MONETARY
                ? DonationTemplate.CURRENCY + " " + amount.toPlainString()
                : items;
    }

    /** Donations made before receipts were stored get a basic summary. */
    public String receiptText() {
        if (receipt != null) {
            return receipt;
        }
        return "Receipt no.: " + reference + "\nDate: " + date + "\nDonor: " + donorName
                + "\nDonation type: " + type + "\n" + details();
    }
}