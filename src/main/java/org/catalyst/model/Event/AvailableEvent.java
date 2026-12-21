package org.catalyst.model.Event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AvailableEvent(int eventId, String name, String description, String location,
                             LocalDateTime startsAt, LocalDateTime endsAt,
                             int availableSeats, BigDecimal ticketPrice) {}
