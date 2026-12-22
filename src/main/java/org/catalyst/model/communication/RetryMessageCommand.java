package org.catalyst.model.communication;

import org.catalyst.service.CommunicationService;

/** Command for retrying one failed delivery or only failed recipients in a broadcast. */
public class RetryMessageCommand implements CommunicationCommand {
    private final CommunicationService receiver;
    private final Message originalMessage;
    private final Integer originalCommunicationId;
    private final int senderUserId;

    /** Backward-compatible constructor for an individual retry. */
    public RetryMessageCommand(CommunicationService receiver, Message originalMessage,
                               int originalCommunicationId) {
        this(receiver, originalMessage, Integer.valueOf(originalCommunicationId), 0);
    }

    /** Constructor for sender-aware individual or broadcast retries. */
    public RetryMessageCommand(CommunicationService receiver, Message originalMessage,
                               Integer originalCommunicationId, int senderUserId) {
        if (receiver == null || originalMessage == null) {
            throw new IllegalArgumentException("Communication service and original message are required.");
        }
        if (originalCommunicationId != null && originalCommunicationId <= 0) {
            throw new IllegalArgumentException("A valid original communication ID is required.");
        }
        this.receiver = receiver;
        this.originalMessage = originalMessage;
        this.originalCommunicationId = originalCommunicationId;
        this.senderUserId = senderUserId;
    }

    @Override
    public DeliveryResult execute() {
        if (originalMessage.getRecipients().size() > 1 || originalCommunicationId == null) {
            return receiver.retryFailedBroadcast(originalMessage, senderUserId);
        }
        return receiver.send(originalMessage, originalCommunicationId, senderUserId);
    }
}
