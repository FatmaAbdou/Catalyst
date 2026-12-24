package org.catalyst.model.communication;

import org.catalyst.service.CommunicationService;

/** Concrete command notifying a beneficiary that their assistance has been distributed. */
public final class NotifyBeneficiaryCommand implements CommunicationCommand {
    private final CommunicationService receiver;
    private final BeneficiaryRecipient beneficiary;
    private final String assistanceDescription;
    private final int senderUserId;

    public NotifyBeneficiaryCommand(CommunicationService receiver, BeneficiaryRecipient beneficiary,
                                    String assistanceDescription, int senderUserId) {
        if (receiver == null || beneficiary == null || assistanceDescription == null
                || assistanceDescription.isBlank()) {
            throw new IllegalArgumentException("Service, beneficiary, and assistance details are required.");
        }
        this.receiver = receiver;
        this.beneficiary = beneficiary;
        this.assistanceDescription = assistanceDescription;
        this.senderUserId = senderUserId;
    }

    @Override
    public DeliveryResult execute() {
        Message message = new Message(0, "Your assistance has been distributed",
                "Dear " + beneficiary.getName() + ",\\n\\n"
                        + "We are pleased to let you know that the following assistance has been recorded as distributed: "
                        + assistanceDescription + ".\\n\\n"
                        + "Thank you,\\nCatalyst");
        message.addRecipient(beneficiary);
        return receiver.sendUsingStrategy(message, senderUserId, false, new EmailChannel());
    }
}
