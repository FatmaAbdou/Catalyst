package org.catalyst.service;

import org.catalyst.model.Event.*;
import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.EventRepository;
import org.catalyst.repo.MessageLog;
import org.catalyst.repo.RecipientDirectory;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;

public class EventService {
    private final EventRepository eventRepository;

    public EventService(EventRepository eventRepository) { this.eventRepository = eventRepository; }

    public int createEvent(EventFactory factory, EventDetails details) throws SQLException {
        return createEvent(factory, details, null);
    }

    public int createEvent(EventFactory factory, EventDetails details, Integer campaignId) throws SQLException {
        validate(details);
        return eventRepository.save(factory.prepareEvent(details), campaignId);
    }

    public int createEvent(User actor, EventFactory factory, EventDetails details, Integer campaignId)
            throws SQLException {
        requireOrganizer(actor);
        validate(details);
        return eventRepository.save(factory.prepareEvent(details), campaignId);
    }

    public void editEvent(int eventId, EventDetails details) throws SQLException {
        validate(details);
        eventRepository.update(eventId, details);
    }

    public void editEvent(int eventId, EventDetails details, Integer campaignId) throws SQLException {
        validate(details);
        eventRepository.update(eventId, details, campaignId);
    }

    public void editEvent(User actor, int eventId, EventDetails details, Integer campaignId) throws SQLException {
        requireOrganizer(actor);
        validate(details);
        eventRepository.update(eventId, details, campaignId);
    }

    public List<EventSummary> listUpcomingEvents() throws SQLException { return eventRepository.findUpcoming(); }

    public List<ManagedEvent> listEvents(User actor) throws SQLException {
        requireOrganizer(actor);
        return eventRepository.findAll();
    }

    public List<EventCampaign> listCampaigns(User actor) throws SQLException {
        requireOrganizer(actor);
        return eventRepository.campaigns();
    }

    public void setStatus(User actor, int eventId, EventStatus status) throws SQLException {
        requireOrganizer(actor);
        if (status == null) throw new IllegalArgumentException("Choose an event status.");
        eventRepository.setStatus(eventId, status);
    }

    public List<EventParticipant> participants(User actor, int eventId) throws SQLException {
        requireOrganizer(actor);
        return eventRepository.participants(eventId);
    }

    public void markAttended(User actor, int eventId, int registrationId) throws SQLException {
        requireOrganizer(actor);
        eventRepository.markAttended(eventId, registrationId);
    }

    public EventNoticeResult sendNotice(User actor, int eventId, EventNoticeType type,
                                        String subject, String body) throws SQLException {
        requireOrganizer(actor);
        if (type == null || subject == null || subject.isBlank() || subject.length() > 200
                || body == null || body.isBlank()) {
            throw new IllegalArgumentException("Choose a notice type, subject (up to 200 characters), and message.");
        }
        ManagedEvent event = eventRepository.findById(eventId);
        if (type == EventNoticeType.CANCELLATION && event.status() != EventStatus.CANCELLED) {
            throw new IllegalStateException("Cancel the event before sending a cancellation notice.");
        }
        if (type == EventNoticeType.REMINDER && event.status() != EventStatus.UPCOMING) {
            throw new IllegalStateException("Reminders are only available for upcoming events.");
        }
        if (type == EventNoticeType.UPDATE && event.status() == EventStatus.CANCELLED) {
            throw new IllegalStateException("Use a cancellation notice for a cancelled event.");
        }
        List<EventParticipant> recipients = eventRepository.participants(eventId).stream().filter(type::includes).toList();
        if (recipients.isEmpty()) throw new IllegalStateException("No participants match this notice.");
        RecipientDirectory directory = new RecipientDirectory();
        for (EventParticipant recipient : recipients) directory.addRecipient(recipient);
        CommunicationService communication = new CommunicationService(directory, new MessageLog());
        int simulated = 0;
        int failed = 0;
        for (EventParticipant recipient : recipients) {
            int noticeId = eventRepository.beginNotice(eventId, recipient, subject.trim(), body.trim());
            DeliveryResult result;
            try {
                result = communication.sendToRecipient(recipient.userId(), subject.trim(), body.trim());
            } catch (RuntimeException exception) {
                result = new DeliveryResult("FAILED", recipient.preferredChannel(), recipient, exception.getMessage());
            }
            try {
                eventRepository.finishNotice(noticeId, result);
            } catch (SQLException exception) {
                throw new SQLException("Notice " + noticeId + " was attempted, but recording its result failed. "
                        + "Check communications before sending again.", exception);
            }
            if (result.isSuccess()) simulated++; else failed++;
        }
        return new EventNoticeResult(recipients.size(), simulated, failed);
    }

    private void requireOrganizer(User actor) throws SQLException {
        if (actor == null || actor.getId() <= 0 || actor.getUserType() != UserType.EVENT_ORGANIZER) {
            throw new SecurityException("Sign in as an event organizer.");
        }
        eventRepository.requireOrganizer(actor.getId());
    }

    private void validate(EventDetails details) {
        if (details == null || details.name() == null || details.name().isBlank()
                || details.location() == null || details.location().isBlank()) {
            throw new IllegalArgumentException("Event name and location are required.");
        }
        if (details.name().trim().length() > 200 || details.location().trim().length() > 255) {
            throw new IllegalArgumentException("Name must be at most 200 characters and location at most 255.");
        }
        if (details.date() == null || details.startTime() == null || details.endTime() == null
                || !details.endTime().after(details.startTime())) {
            throw new IllegalArgumentException("Choose a date and an end time after the start time on that day.");
        }
        if (details.capacity() <= 0) throw new IllegalArgumentException("Capacity must be greater than zero.");
        validateMoney(details.ticketPrice(), "Ticket price");
        validateMoney(details.fundraisingGoal(), "Fundraising goal");
        if ((details.instructor() != null && details.instructor().length() > 200)
                || (details.topic() != null && details.topic().length() > 200)) {
            throw new IllegalArgumentException("Instructor and topic must be at most 200 characters.");
        }
    }

    private void validateMoney(float value, String name) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException(name + " must be a nonnegative amount.");
        try {
            BigDecimal amount = new BigDecimal(Float.toString(value)).setScale(2, java.math.RoundingMode.UNNECESSARY);
            if (amount.precision() > 12) throw new IllegalArgumentException(name + " is too large.");
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(name + " must have at most two decimal places.");
        }
    }
}
