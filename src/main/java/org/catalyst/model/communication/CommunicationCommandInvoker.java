package org.catalyst.model.communication;

public class CommunicationCommandInvoker {

    private CommunicationCommand command;

    public void setCommand(CommunicationCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("Command cannot be null.");
        }

        this.command = command;
    }

    public DeliveryResult executeCommand() {
        if (command == null) {
            throw new IllegalStateException("No command has been assigned.");
        }

        return command.execute();
    }
}