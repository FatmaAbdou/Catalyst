package org.catalyst.model.volunteer;

import org.catalyst.model.ServiceHour;

public interface AssignmentState {
    void logHours(VolunteerAssignment assignment, ServiceHour hours);

    void complete(VolunteerAssignment assignment);

    void cancel(VolunteerAssignment assignment);

    boolean canDelete(VolunteerAssignment assignment);

    default boolean isCompleted() {
        return false;
    }

    String name();

    static AssignmentState fromName(String name) {
        if (name == null) {
            throw new IllegalArgumentException("An assignment status is required.");
        }
        return switch (name) {
            case "ASSIGNED" -> new AssignedState();
            case "COMPLETED" -> new CompletedState();
            case "CANCELLED", "UNASSIGNED" -> new CancelledState();
            default -> throw new IllegalArgumentException(
                    "Unknown volunteer assignment status: " + name);
        };
    }
}
