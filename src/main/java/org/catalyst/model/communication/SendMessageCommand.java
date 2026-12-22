package org.catalyst.model.communication;

import org.catalyst.service.CommunicationService;

public class SendMessageCommand implements CommunicationCommand {

    private final CommunicationService receiver;
    private final Message message;

    public SendMessageCommand(CommunicationService receiver, Message message) {
        if (receiver == null || message == null) {
            throw new IllegalArgumentException(
                    "Communication service and message are required."
            );
        }

        this.receiver = receiver;
        this.message = message;
    }

    @Override
    public DeliveryResult execute() {
        return receiver.send(message);
    }
}