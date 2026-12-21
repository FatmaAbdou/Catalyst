package org.catalyst.model.assistance;

public class PendingState implements AssistanceState {

    @Override
    public void approve(AssistanceRecord record) {
        record.transitionTo(new ApprovedState());
    }

    @Override
    public void reject(AssistanceRecord record) {
        record.transitionTo(new RejectedState());
    }

    @Override
    public AssistanceStatus getStatus() {
        return AssistanceStatus.PENDING;
    }
}
