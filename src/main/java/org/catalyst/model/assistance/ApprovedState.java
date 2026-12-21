package org.catalyst.model.assistance;

import org.catalyst.model.assistance.AssistanceRecord.DistributionRecorder;
import org.catalyst.model.beneficiary.Beneficiary;

import java.sql.SQLException;
import java.time.LocalDate;

final class ApprovedState implements AssistanceState {

    @Override
    public AssistanceStatus getStatus() {
        return AssistanceStatus.APPROVED;
    }

    @Override
    public void distribute(
            AssistanceRecord record,
            Beneficiary beneficiary,
            LocalDate deliveryDate,
            DistributionRecorder recorder) throws SQLException {

        record.executeDistribution(beneficiary, deliveryDate, recorder);
        record.transitionTo(new DistributedState());
    }
}