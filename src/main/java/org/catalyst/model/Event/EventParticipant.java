package org.catalyst.model.Event;

import org.catalyst.model.communication.Recipient;

public record EventParticipant(int registrationId, int userId, String name, String email,
                                String phone, String preferredChannel, boolean active,
                                String status, String ticketReference, boolean attended,
                                boolean cancelledByEvent) implements Recipient {
    @Override public int getId() { return userId; }
    @Override public String getName() { return name; }
    @Override public String getEmail() { return email; }
    @Override public String getPhone() { return phone; }
    @Override public String getSocialHandle() { return null; }
    @Override public String getPreferredChannel() { return preferredChannel; }
    @Override public boolean isOptedIn() { return active; }
}
