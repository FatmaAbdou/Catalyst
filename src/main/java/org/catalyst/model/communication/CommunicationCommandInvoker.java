package org.catalyst.model.communication;

/** Invoker: stores one command and invokes it without knowing its concrete type. */
public final class CommunicationCommandInvoker {
    private CommunicationCommand command;

    public void setCommand(CommunicationCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("A command is required.");
        }
        this.command = command;
    }

    public DeliveryResult executeCommand() {
        if (command == null) {
            throw new IllegalStateException("No command has been configured.");
        }
        return command.execute();
    }

    public void clearCommand() {
        command = null;
    }
}
