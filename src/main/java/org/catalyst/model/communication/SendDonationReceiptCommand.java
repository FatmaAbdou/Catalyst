package org.catalyst.model.communication;

import org.catalyst.model.user.Donor;
import org.catalyst.service.CommunicationService;

/** Concrete command that sends a saved donation receipt to its donor by email. */
public final class SendDonationReceiptCommand implements CommunicationCommand {
    private final CommunicationService receiver;
    private final Donor donor;
    private final String subject;
    private final String receipt;
    private final int senderUserId;

    public SendDonationReceiptCommand(CommunicationService receiver, Donor donor,
                                      String subject, String receipt, int senderUserId) {
        if (receiver == null || donor == null || subject == null || subject.isBlank()
                || receipt == null || receipt.isBlank()) {
            throw new IllegalArgumentException("Communication service, donor, subject, and receipt are required.");
        }
        this.receiver = receiver;
        this.donor = donor;
        this.subject = subject;
        this.receipt = receipt;
        this.senderUserId = senderUserId;
    }

    @Override
    public DeliveryResult execute() {
        Message message = new Message(0, subject, receipt);
        message.addRecipient(donor);
        return receiver.sendUsingStrategy(message, senderUserId, false, new EmailChannel());
    }
}
