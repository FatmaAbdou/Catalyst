package org.catalyst.model.volunteer;

import org.catalyst.model.ServiceHour;

public final class AssignedState implements AssignmentState {
    @Override
    public void logHours(VolunteerAssignment assignment, ServiceHour hours) {
        assignment.addHour(hours);
    }

    @Override
    public void complete(VolunteerAssignment assignment) {
        assignment.setState(new CompletedState());
    }

    @Override
    public void cancel(VolunteerAssignment assignment) {
        assignment.setState(new CancelledState());
    }

    @Override
    public boolean canDelete(VolunteerAssignment assignment) {
        return assignment.getHours().isEmpty();
    }

    @Override
    public String name() {
        return "ASSIGNED";
    }
}
