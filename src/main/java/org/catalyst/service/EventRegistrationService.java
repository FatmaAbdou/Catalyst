package org.catalyst.service;

import org.catalyst.model.Event.AvailableEvent;
import org.catalyst.model.Event.EventNotice;
import org.catalyst.model.Event.EventRegistrationSummary;
import org.catalyst.model.payment.PaymentMethod;
import org.catalyst.model.payment.PaymentResult;
import org.catalyst.model.payment.PaymentStrategy;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.DatabaseConnection;
import org.catalyst.repo.EventRegistrationRepository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

public final class EventRegistrationService {
    private final EventRegistrationRepository registrationRepository;

    private record RegistrationTerms(int capacity, BigDecimal ticketPrice) {}
    private record Reservation(int registrationId, int paymentId, BigDecimal amount) {}

    public EventRegistrationService(EventRegistrationRepository registrationRepository) {
        this.registrationRepository = registrationRepository;
    }

    // Preserve the existing entry point for free events.
    public int register(int userId, int eventId) throws SQLException {
        return register(userId, eventId, null, null, null);
    }

    public int register(int userId, int eventId, PaymentStrategy strategy, String paymentDetail)
            throws SQLException {
        return register(userId, eventId, strategy, paymentDetail, null);
    }

    private int register(int userId, int eventId, PaymentStrategy strategy, String paymentDetail,
                         BigDecimal displayedPrice) throws SQLException {
        Reservation reservation = reserve(userId, eventId, strategy, paymentDetail, displayedPrice);
        if (reservation.paymentId() == 0) {
            return reservation.registrationId();
        }

        // Payment runs after committing the seat reservation and releasing the event lock.
        PaymentResult result;
        try {
            result = strategy.pay(reservation.amount(), paymentDetail);
            if (result == null || result.status() == null) {
                throw new IllegalStateException("Payment returned no valid result.");
            }
            if (result.isConfirmed() && (result.providerReference() == null
                    || result.providerReference().isBlank())) {
                throw new IllegalStateException("Confirmed payment has no provider reference.");
            }
        } catch (RuntimeException exception) {
            // An exception does not prove payment failed. Keep the pending record for reconciliation.
            throw new IllegalStateException("Payment outcome is unknown for registration "
                    + reservation.registrationId() + ". Check it before retrying payment.", exception);
        }

        try {
            savePaymentResult(reservation, result);
        } catch (SQLException exception) {
            throw new SQLException("Payment returned " + result.status() + " for registration "
                    + reservation.registrationId() + ", but saving the result could not be confirmed. "
                    + "Check payment " + reservation.paymentId() + " with provider reference "
                    + result.providerReference() + " before retrying.", exception);
        }
        // The caller can retrieve the persisted registration/payment status for display.
        return reservation.registrationId();
    }

    private Reservation reserve(int userId, int eventId, PaymentStrategy strategy, String paymentDetail,
                                BigDecimal displayedPrice) throws SQLException {
        if (userId <= 0 || eventId <= 0) {
            throw new IllegalArgumentException("Choose a saved user and event.");
        }
        try (Connection connection = DatabaseConnection.getInstance().openConnection()) {
            connection.setAutoCommit(false);
            try {
                RegistrationTerms terms = lockUpcomingEvent(connection, eventId);
                if (displayedPrice != null && displayedPrice.compareTo(terms.ticketPrice()) != 0) {
                    throw new IllegalStateException("The ticket price changed. Refresh events before registering.");
                }
                boolean paid = terms.ticketPrice().signum() > 0;
                if (paid && (strategy == null || (strategy.getMethod() != PaymentMethod.CARD
                        && strategy.getMethod() != PaymentMethod.INSTAPAY))) {
                    throw new IllegalArgumentException("Choose Card or InstaPay for a paid event.");
                }
                if (paid) {
                    strategy.validate(paymentDetail); // before a seat or payment row is created
                }
                if (registrationRepository.hasActiveRegistration(connection, eventId, userId)) {
                    throw new IllegalStateException("This user is already registered for the event.");
                }
                if (countReservedSeats(connection, eventId) >= terms.capacity()) {
                    throw new IllegalStateException("This event is full.");
                }

                int registrationId;
                int paymentId = 0;
                if (paid) {
                    registrationId = registrationRepository.insertPending(connection, eventId, userId);
                    paymentId = registrationRepository.insertPendingPayment(
                            connection, registrationId, terms.ticketPrice(), strategy.getMethod());
                } else {
                    registrationId = registrationRepository.insertConfirmed(
                            connection, eventId, userId, UUID.randomUUID().toString());
                }
                connection.commit();
                return new Reservation(registrationId, paymentId, terms.ticketPrice());
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    private void savePaymentResult(Reservation reservation, PaymentResult result) throws SQLException {
        boolean confirmedRegistration;
        try (Connection connection = DatabaseConnection.getInstance().openConnection()) {
            connection.setAutoCommit(false);
            try {
                confirmedRegistration = registrationRepository.applyPaymentResult(
                        connection, reservation.registrationId(), reservation.paymentId(), result);
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
        if (result.isConfirmed() && !confirmedRegistration) {
            throw new IllegalStateException("Payment was recorded for registration "
                    + reservation.registrationId() + ", but the signup or event no longer allows confirmation. "
                    + "Organizer review and a refund decision are required.");
        }
    }

    private RegistrationTerms lockUpcomingEvent(Connection connection, int eventId) throws SQLException {
        String sql = """
                SELECT status, capacity, ticket_price
                FROM events WHERE event_id = ? FOR UPDATE
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, eventId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new IllegalArgumentException("Event not found: " + eventId);
                if (!"UPCOMING".equals(result.getString("status"))) {
                    throw new IllegalStateException("This event is closed for registration.");
                }
                return new RegistrationTerms(result.getInt("capacity"), result.getBigDecimal("ticket_price"));
            }
        }
    }

    private int countReservedSeats(Connection connection, int eventId) throws SQLException {
        String sql = """
                SELECT COUNT(*) FROM event_registrations
                WHERE event_id = ? AND registration_status <> 'CANCELLED'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, eventId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }

    public void cancelRegistration(int userId, int registrationId) throws SQLException {
        try (Connection connection = DatabaseConnection.getInstance().openConnection()) {
            if (!registrationRepository.cancel(connection, registrationId, userId)) {
                throw new IllegalStateException("No active registration was found for this user.");
            }
        }
    }

    private void rollback(Connection connection, Exception original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            original.addSuppressed(rollbackException);
        }
    }

    public boolean canRegister(User actor) {
        return actor != null && actor.getId() > 0
                && (actor.getUserType() == UserType.DONOR
                || actor.getUserType() == UserType.VOLUNTEER);
    }

    private void requireParticipant(User actor) {
        if (!canRegister(actor)) {
            throw new SecurityException("Sign in as a donor or volunteer to register for events.");
        }
    }

    public List<AvailableEvent> listAvailableEvents(User actor) throws SQLException {
        requireParticipant(actor);
        return registrationRepository.findAvailableEvents();
    }

    public List<EventRegistrationSummary> listMyRegistrations(User actor) throws SQLException {
        requireParticipant(actor);
        return registrationRepository.findForUser(actor.getId());
    }

    public int register(User actor, int eventId, PaymentStrategy strategy, String paymentDetail,
                        BigDecimal displayedPrice) throws SQLException {
        requireParticipant(actor);
        if (displayedPrice == null) throw new IllegalArgumentException("Refresh the event price.");
        return register(actor.getId(), eventId, strategy, paymentDetail, displayedPrice);
    }

    public void cancelRegistration(User actor, int registrationId) throws SQLException {
        requireParticipant(actor);
        try (Connection connection = DatabaseConnection.getInstance().openConnection()) {
            connection.setAutoCommit(false);
            try {
                registrationRepository.cancelForParticipant(connection, registrationId, actor.getId());
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    public List<EventNotice> listEventNotices(User actor) throws SQLException {
        requireParticipant(actor);
        return registrationRepository.findEventNotices(actor.getId());
    }

    public void markEventNoticeRead(User actor, int noticeId) throws SQLException {
        requireParticipant(actor);
        registrationRepository.markEventNoticeRead(actor.getId(), noticeId);
    }
}