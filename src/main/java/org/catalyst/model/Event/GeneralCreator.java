package org.catalyst.model.Event;

public final class GeneralCreator extends EventFactory {
    @Override
    public Event createEvent(EventDetails details) {
        return new GeneralEvent(details);
    }
}
