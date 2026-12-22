package org.catalyst.model.communication;

import org.catalyst.service.CommunicationService;

public class RetryMessageCommand implements CommunicationCommand {

    private final CommunicationService receiver;
    private final Message originalMessage;
    private final int originalCommunicationId;

    public RetryMessageCommand(
            CommunicationService receiver,
            Message originalMessage,
            int originalCommunicationId
    ) {
        if (receiver == null || originalMessage == null) {
            throw new IllegalArgumentException(
                    "Communication service and original message are required."
            );
        }

        if (originalCommunicationId <= 0) {
            throw new IllegalArgumentException(
                    "A valid original communication ID is required."
            );
        }

        this.receiver = receiver;
        this.originalMessage = originalMessage;
        this.originalCommunicationId = originalCommunicationId;
    }

    @Override
    public DeliveryResult execute() {
        // Creates a new attempt linked to the original database record.
        return receiver.send(originalMessage, originalCommunicationId);
    }
}
