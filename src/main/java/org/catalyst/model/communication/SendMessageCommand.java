package org.catalyst.model.communication;

import org.catalyst.service.CommunicationService;

/** Concrete command for an individual message or recipient broadcast. */
public final class SendMessageCommand implements CommunicationCommand {
    private final CommunicationService receiver;
    private final Message message;
    private final int senderUserId;
    private final boolean broadcast;
    private final CommunicationStrategy strategyOverride;
    private final boolean useStrategyOverride;

    public SendMessageCommand(CommunicationService receiver, Message message) {
        this(receiver, message, 0, false);
    }

    public SendMessageCommand(CommunicationService receiver, Message message,
                              int senderUserId, boolean broadcast) {
        this(receiver, message, senderUserId, broadcast, null, false);
    }

    /** Allows an integration command to explicitly choose preferred-channel routing. */
    public SendMessageCommand(CommunicationService receiver, Message message,
                              int senderUserId, boolean broadcast,
                              CommunicationStrategy strategyOverride) {
        this(receiver, message, senderUserId, broadcast, strategyOverride, true);
    }

    private SendMessageCommand(CommunicationService receiver, Message message,
                               int senderUserId, boolean broadcast,
                               CommunicationStrategy strategyOverride, boolean useStrategyOverride) {
        if (receiver == null || message == null) {
            throw new IllegalArgumentException("Communication service and message are required.");
        }
        this.receiver = receiver;
        this.message = message;
        this.senderUserId = senderUserId;
        this.broadcast = broadcast;
        this.strategyOverride = strategyOverride;
        this.useStrategyOverride = useStrategyOverride;
    }

    @Override
    public DeliveryResult execute() {
        return useStrategyOverride
                ? receiver.sendUsingStrategy(message, senderUserId, broadcast, strategyOverride)
                : receiver.send(message, senderUserId, broadcast);
    }
}
