package org.catalyst.model.assistance;

final class EvaluatedState implements AssistanceState {

    @Override
    public AssistanceStatus getStatus() {
        return AssistanceStatus.EVALUATED;
    }

    @Override
    public void evaluate(AssistanceRecord record, ImpactEvaluation evaluation) {
        record.appendEvaluation(evaluation);
    }
}
