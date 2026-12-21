package org.catalyst.model.volunteer;

import org.catalyst.model.ServiceHour;

public final class CancelledState implements AssignmentState {
    @Override
    public void logHours(VolunteerAssignment assignment, ServiceHour hours) {
        throw new IllegalStateException("Cannot log hours on a cancelled assignment.");
    }

    @Override
    public void complete(VolunteerAssignment assignment) {
        throw new IllegalStateException("Cannot complete a cancelled assignment.");
    }

    @Override
    public void cancel(VolunteerAssignment assignment) {
        throw new IllegalStateException("The assignment is already cancelled.");
    }

    @Override
    public boolean canDelete(VolunteerAssignment assignment) {
        return assignment.getHours().isEmpty();
    }

    @Override
    public String name() {
        return "CANCELLED";
    }
}
