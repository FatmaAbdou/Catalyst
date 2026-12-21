package org.catalyst.model.assistance;

import org.catalyst.model.assistance.AssistanceRecord.DistributionRecorder;
import org.catalyst.model.beneficiary.Beneficiary;

import java.sql.SQLException;
import java.time.LocalDate;

public interface AssistanceState {

    AssistanceStatus getStatus();

    default void approve(AssistanceRecord record) {
        throw invalidOperation("approve");
    }

    default void reject(AssistanceRecord record) {
        throw invalidOperation("reject");
    }

    default void distribute(
            AssistanceRecord record,
            Beneficiary beneficiary,
            LocalDate deliveryDate,
            DistributionRecorder recorder) throws SQLException {
        throw invalidOperation("distribute");
    }

    default void evaluate(AssistanceRecord record, ImpactEvaluation evaluation) {
    throw invalidOperation("evaluate");
    }

    private IllegalStateException invalidOperation(String operation) {
        return new IllegalStateException(
                "Cannot " + operation + " assistance in "
                        + getClass().getSimpleName() + "."
        );
    }
}
