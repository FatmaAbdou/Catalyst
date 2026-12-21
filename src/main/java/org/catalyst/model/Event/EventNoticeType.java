package org.catalyst.model.Event;

public enum EventNoticeType {
    REMINDER("Reminder"), UPDATE("Event update"), CANCELLATION("Cancellation notice");
    private final String label;
    EventNoticeType(String label) { this.label = label; }
    public boolean includes(EventParticipant participant) {
        return switch (this) {
            case REMINDER -> "CONFIRMED".equals(participant.status());
            case UPDATE -> !"CANCELLED".equals(participant.status());
            case CANCELLATION -> participant.cancelledByEvent();
        };
    }
    @Override public String toString() { return label; }
}
