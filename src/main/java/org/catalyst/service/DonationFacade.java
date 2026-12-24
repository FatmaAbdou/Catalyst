package org.catalyst.service;

import org.catalyst.model.donation.DonationRequest;
import org.catalyst.model.donation.DonationTemplate;
import org.catalyst.model.donation.DonationType;
import org.catalyst.model.donation.InKindDonation;
import org.catalyst.model.donation.MonetaryDonation;
import org.catalyst.model.payment.PaymentMethod;
import org.catalyst.model.payment.PaymentStrategy;
import org.catalyst.model.receipt.Branding;
import org.catalyst.model.receipt.QRCode;
import org.catalyst.model.receipt.Receipt;
import org.catalyst.model.receipt.TaxStatement;
import org.catalyst.model.receipt.ThankYouMessage;
import org.catalyst.model.user.Donor;
import org.catalyst.repo.DonationRepository;

import java.sql.SQLException;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** One entry point for donating: look up donor, process, save, decorate, notify. */
public final class DonationFacade {
    private boolean receiptSent;
    private static final Logger LOGGER = Logger.getLogger(DonationFacade.class.getName());

    private final DonorLookup donors;
    private final Map<PaymentMethod, PaymentStrategy> payments;
    private final DonationNotifier notifier;
    private final String organizationName;
    private final DonationRepository repository;
    

    public DonationFacade(DonorLookup donors, Map<PaymentMethod, PaymentStrategy> payments,
            DonationNotifier notifier, String organizationName, DonationRepository repository) {
        this.donors = donors;
        this.payments = payments;
        this.notifier = notifier;
        this.organizationName = organizationName;
        this.repository = repository;
    }

    public Receipt donate(DonationRequest request) throws SQLException {
        Donor donor = donors.findById(request.donorId())
                .orElseThrow(() -> new IllegalArgumentException("No active donor account uses that email."));
        DonationTemplate donation = createDonation(donor, request);
        Receipt receipt = donation.processDonation();
        repository.save(donation);
        receipt = decorate(receipt, donation, request);
        storeReceipt(donation.getReference(), receipt);
        notifyDonor(donor, receipt);
        return receipt;
    }

    private DonationTemplate createDonation(Donor donor, DonationRequest request) {
        if (request.type() == DonationType.IN_KIND) {
            return new InKindDonation(donor, request.items(), request.estimatedValue());
        }
        if (request.method() == null) {
            throw new IllegalArgumentException("Choose a payment method.");
        }
        return new MonetaryDonation(donor, request.amount(), request.method(),
                payments.get(request.method()), request.paymentDetail());
    }

    private Receipt decorate(Receipt receipt, DonationTemplate donation, DonationRequest request) {
        if (request.taxId() != null && !request.taxId().isBlank()) {
            receipt = new TaxStatement(receipt, request.taxId().trim(), donation.getValue());
        }
        if (request.includeQrCode()) {
            receipt = new QRCode(receipt, "catalyst://receipt/" + donation.getReference());
        }
        receipt = new ThankYouMessage(receipt, "Thank you for your generosity.");
        return new Branding(receipt, "✿", organizationName);
    }
    public boolean isReceiptSent() {
        return receiptSent;
    }

    /** A failed notification must not undo a donation that is already saved. */
    private void notifyDonor(Donor donor, Receipt receipt) {
        receiptSent = false;
        try {
            notifier.send(donor, "Your donation receipt", receipt.PrintReceipt());
            receiptSent = true;
        } catch (RuntimeException exception) {
            LOGGER.log(Level.WARNING, "Could not send the receipt to the donor.", exception);
        }
    }

    private void storeReceipt(String reference, Receipt receipt) {
        try {
            repository.saveReceipt(reference, receipt.PrintReceipt());
        } catch (SQLException exception) {
            LOGGER.log(Level.WARNING, "Could not store the receipt.", exception);
        }
    }
}