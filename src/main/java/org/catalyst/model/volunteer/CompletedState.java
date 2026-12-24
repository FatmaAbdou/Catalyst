package org.catalyst.model.volunteer;

import org.catalyst.model.ServiceHour;

public final class CompletedState implements AssignmentState {
    @Override
    public void logHours(VolunteerAssignment assignment, ServiceHour hours) {
        throw new IllegalStateException("Cannot log hours on a completed assignment.");
    }

    @Override
    public void complete(VolunteerAssignment assignment) {
        throw new IllegalStateException("The assignment is already completed.");
    }

    @Override
    public void cancel(VolunteerAssignment assignment) {
        throw new IllegalStateException("Cannot cancel a completed assignment.");
    }

    @Override
    public boolean canDelete(VolunteerAssignment assignment) {
        return false;
    }

    @Override
    public boolean isCompleted() {
        return true;
    }

    @Override
    public String name() {
        return "COMPLETED";
    }
}
