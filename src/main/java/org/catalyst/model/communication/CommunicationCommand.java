package org.catalyst.model.communication;

/** Command interface: encapsulates a communication request. */
@FunctionalInterface
public interface CommunicationCommand {
    DeliveryResult execute();
}
