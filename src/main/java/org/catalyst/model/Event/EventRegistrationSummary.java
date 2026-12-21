package org.catalyst.model.Event;

import java.time.LocalDateTime;

public record EventRegistrationSummary(int registrationId, int eventId, String eventName,
                                       LocalDateTime startsAt, String location, String eventStatus,
                                       String registrationStatus, String ticketReference,
                                       String paymentStatus) {}
