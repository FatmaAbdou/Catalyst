package org.catalyst.model.Event;

public record ManagedEvent(int id, String type, EventDetails details, Integer campaignId,
                            EventStatus status, int reservedSeats) {
    @Override public String toString() { return details.name() + " (#" + id + ")"; }
}
