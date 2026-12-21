package org.catalyst.model.assistance;

final class DistributedState implements AssistanceState {

    @Override
    public void evaluate(AssistanceRecord record, ImpactEvaluation evaluation) {
        record.appendEvaluation(evaluation);
        record.transitionTo(new EvaluatedState());
    }

    @Override
    public AssistanceStatus getStatus() {
        return AssistanceStatus.DISTRIBUTED;
    }
}
