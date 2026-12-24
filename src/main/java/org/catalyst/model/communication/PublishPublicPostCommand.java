package org.catalyst.model.communication;

import org.catalyst.service.CommunicationService;

/** Concrete command for publishing an organization-wide social post. */
public final class PublishPublicPostCommand implements CommunicationCommand {
    private final CommunicationService receiver;
    private final Message message;
    private final int senderUserId;

    public PublishPublicPostCommand(CommunicationService receiver, Message message, int senderUserId) {
        if (receiver == null || message == null || senderUserId <= 0) {
            throw new IllegalArgumentException("Service, post, and signed-in sender are required.");
        }
        this.receiver = receiver;
        this.message = message;
        this.senderUserId = senderUserId;
    }

    @Override
    public DeliveryResult execute() {
        if (!message.getRecipients().isEmpty()) {
            throw new IllegalArgumentException("A public post cannot have personal recipients.");
        }
        return receiver.send(message, senderUserId, false);
    }
}
