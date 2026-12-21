package org.catalyst.model.Event;

import java.time.LocalDateTime;

public record EventNotice(int id, String eventName, String subject, String body,
                           LocalDateTime sentAt, String channel, String deliveryStatus, boolean read) {
    @Override public String toString() {
        return (read ? "" : "●  ") + subject + " · " + eventName + " · " + sentAt.toLocalDate();
    }
}
