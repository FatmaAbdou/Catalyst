package org.catalyst.model.assistance;

final class RejectedState implements AssistanceState {
    // Rejected is terminal, so all operations use the interface defaults.

    @Override
    public AssistanceStatus getStatus() {
        return AssistanceStatus.REJECTED;
    }
}