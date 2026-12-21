package org.catalyst.model.Event;

public record EventCampaign(Integer id, String name) {
    @Override public String toString() { return name; }
}
