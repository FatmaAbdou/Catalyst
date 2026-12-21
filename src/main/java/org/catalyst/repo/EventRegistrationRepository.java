package org.catalyst.repo;

import org.catalyst.model.Event.EventNotice;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.time.LocalDateTime;
import org.catalyst.model.Event.AvailableEvent;
import org.catalyst.model.Event.EventRegistrationSummary;
import org.catalyst.model.payment.PaymentMethod;
import org.catalyst.model.payment.PaymentResult;
import org.catalyst.model.payment.PaymentStatus;

public final class EventRegistrationRepository {

    public void cancelForParticipant(Connection connection, int registrationId, int userId)
            throws SQLException {
        String sql = """
                SELECT r.registration_status FROM event_registrations r
                JOIN events e ON e.event_id = r.event_id
                WHERE r.registration_id = ? AND r.user_id = ?
                FOR UPDATE OF e, r
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, registrationId);
            statement.setInt(2, userId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || "CANCELLED".equals(result.getString("registration_status"))) {
                    throw new IllegalStateException("No active registration was found for this user.");
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT 1 FROM payment_transactions
                WHERE registration_id = ? AND status = 'CONFIRMED'
                """)) {
            statement.setInt(1, registrationId);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    throw new IllegalStateException("Contact the organizer for paid cancellation and refund review.");
                }
            }
        }
        if (!cancel(connection, registrationId, userId)) {
            throw new IllegalStateException("The registration could not be cancelled.");
        }
    }

    public boolean hasActiveRegistration(Connection connection, int eventId, int userId)
            throws SQLException {
        String sql = """
                SELECT 1 FROM event_registrations
                WHERE event_id = ? AND user_id = ? AND registration_status <> 'CANCELLED'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, eventId);
            statement.setInt(2, userId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    public int insertConfirmed(
            Connection connection, int eventId, int userId, String ticketReference)
            throws SQLException {
        String sql = """
                INSERT INTO event_registrations
                    (event_id, user_id, registration_status, ticket_reference)
                VALUES (?, ?, 'CONFIRMED', ?)
                RETURNING registration_id
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, eventId);
            statement.setInt(2, userId);
            statement.setString(3, ticketReference);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("The database did not return a registration ID.");
                }
                return result.getInt("registration_id");
            }
        }
    }
    public boolean cancel(Connection connection, int registrationId, int userId)
            throws SQLException {
        String sql = """
            UPDATE event_registrations
            SET registration_status = 'CANCELLED'
            WHERE registration_id = ?
              AND user_id = ?
              AND registration_status IN ('PENDING', 'CONFIRMED')
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, registrationId);
            statement.setInt(2, userId);
            return statement.executeUpdate() == 1;
        }
    }
    public int insertPending(Connection connection, int eventId, int userId)
            throws SQLException {
        String sql = """
            INSERT INTO event_registrations
                (event_id, user_id, registration_status)
            VALUES (?, ?, 'PENDING')
            RETURNING registration_id
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, eventId);
            statement.setInt(2, userId);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("The database did not return a registration ID.");
                }
                return result.getInt("registration_id");
            }
        }
    }
    public int insertPendingPayment(Connection connection, int registrationId,
                                    BigDecimal amount, PaymentMethod method) throws SQLException {
        String sql = """
                INSERT INTO payment_transactions (registration_id, payment_method, amount, status)
                VALUES (?, ?, ?, 'PENDING') RETURNING payment_id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, registrationId);
            statement.setString(2, method.name());
            statement.setBigDecimal(3, amount);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("No payment ID was returned.");
                return result.getInt("payment_id");
            }
        }
    }

    /** Call within a transaction. Payment and ticket changes commit together. */
    public boolean applyPaymentResult(Connection connection, int registrationId, int paymentId,
                                      PaymentResult payment) throws SQLException {
        Objects.requireNonNull(payment, "Payment result is required.");
        Objects.requireNonNull(payment.status(), "Payment status is required.");
        if (payment.isConfirmed() && (payment.providerReference() == null
                || payment.providerReference().isBlank())) {
            throw new IllegalArgumentException("Confirmed payment requires a provider reference.");
        }
        String registrationStatus;
        String eventStatus;
        String savedPaymentStatus;
        String savedReference;
        String lockSql = """
                SELECT r.registration_status, e.status AS event_status,
                       p.status AS payment_status, p.provider_reference
                FROM event_registrations r
                JOIN events e ON e.event_id = r.event_id
                JOIN payment_transactions p ON p.registration_id = r.registration_id
                WHERE r.registration_id = ? AND p.payment_id = ?
                FOR UPDATE OF e, r, p
                """;
        try (PreparedStatement statement = connection.prepareStatement(lockSql)) {
            statement.setInt(1, registrationId);
            statement.setInt(2, paymentId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("Payment does not match this registration.");
                registrationStatus = result.getString("registration_status");
                eventStatus = result.getString("event_status");
                savedPaymentStatus = result.getString("payment_status");
                savedReference = result.getString("provider_reference");
            }
        }
        if (!"PENDING".equals(savedPaymentStatus)) {
            if (!savedPaymentStatus.equals(payment.status().name())
                    || !Objects.equals(savedReference, payment.providerReference())) {
                throw new SQLException("A different final payment result is already recorded.");
            }
            return "CONFIRMED".equals(registrationStatus);
        }

        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE payment_transactions SET status = ?, provider_reference = ?
                WHERE payment_id = ? AND registration_id = ?
                """)) {
            statement.setString(1, payment.status().name());
            statement.setString(2, payment.providerReference());
            statement.setInt(3, paymentId);
            statement.setInt(4, registrationId);
            statement.executeUpdate();
        }
        if (!"PENDING".equals(registrationStatus)) {
            return "CONFIRMED".equals(registrationStatus);
        }

        if (payment.isConfirmed() && "UPCOMING".equals(eventStatus)) {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE event_registrations
                    SET registration_status = 'CONFIRMED', ticket_reference = ?
                    WHERE registration_id = ? AND registration_status = 'PENDING'
                    """)) {
                statement.setString(1, UUID.randomUUID().toString());
                statement.setInt(2, registrationId);
                return statement.executeUpdate() == 1;
            }
        }
        if (payment.status() == PaymentStatus.FAILED
                || !"UPCOMING".equals(eventStatus)) {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE event_registrations SET registration_status = 'CANCELLED'
                    WHERE registration_id = ? AND registration_status = 'PENDING'
                    """)) {
                statement.setInt(1, registrationId);
                statement.executeUpdate();
            }
        }
        return false;
    }

    public List<AvailableEvent> findAvailableEvents()
            throws SQLException {
        String sql = """
                SELECT e.event_id, e.name, e.description, e.location, e.starts_at, e.ends_at,
                       e.ticket_price, GREATEST(e.capacity - COUNT(r.registration_id), 0) AS available
                FROM events e
                LEFT JOIN event_registrations r ON r.event_id = e.event_id
                    AND r.registration_status <> 'CANCELLED'
                WHERE e.status = 'UPCOMING'
                GROUP BY e.event_id
                ORDER BY e.starts_at, e.event_id
                """;
        var events = new ArrayList<AvailableEvent>();
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                events.add(new AvailableEvent(
                        result.getInt("event_id"), result.getString("name"),
                        result.getString("description"), result.getString("location"),
                        result.getObject("starts_at", LocalDateTime.class),
                        result.getObject("ends_at", LocalDateTime.class),
                        result.getInt("available"), result.getBigDecimal("ticket_price")));
            }
        }
        return events;
    }

    public List<EventRegistrationSummary> findForUser(int userId)
            throws SQLException {
        String sql = """
                SELECT r.registration_id, r.event_id, e.name, e.starts_at, e.location,
                       e.status AS event_status, r.registration_status, r.ticket_reference,
                       p.status AS payment_status
                FROM event_registrations r
                JOIN events e ON e.event_id = r.event_id
                LEFT JOIN LATERAL (
                    SELECT status FROM payment_transactions
                    WHERE registration_id = r.registration_id
                    ORDER BY payment_id DESC LIMIT 1
                ) p ON TRUE
                WHERE r.user_id = ?
                ORDER BY r.registered_at DESC, r.registration_id DESC
                """;
        var registrations = new ArrayList<EventRegistrationSummary>();
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    registrations.add(new EventRegistrationSummary(
                            result.getInt("registration_id"), result.getInt("event_id"),
                            result.getString("name"), result.getObject("starts_at", LocalDateTime.class),
                            result.getString("location"), result.getString("event_status"),
                            result.getString("registration_status"), result.getString("ticket_reference"),
                            result.getString("payment_status")));
                }
            }
        }
        return registrations;
    }

    public List<EventNotice> findEventNotices(int userId) throws SQLException {
        List<EventNotice> notices = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT c.communication_id, e.name AS event_name, c.subject, c.message_content,
                            c.sent_at, c.channel, c.sending_status, c.read_at
                     FROM communications c JOIN events e ON e.event_id = c.event_id
                     WHERE c.recipient_user_id = ?
                     ORDER BY c.sent_at DESC, c.communication_id DESC
                     """)) {
            statement.setInt(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) notices.add(new EventNotice(result.getInt("communication_id"),
                        result.getString("event_name"), result.getString("subject"), result.getString("message_content"),
                        result.getObject("sent_at", LocalDateTime.class), result.getString("channel"),
                        result.getString("sending_status"), result.getTimestamp("read_at") != null));
            }
        }
        return notices;
    }

    public void markEventNoticeRead(int userId, int noticeId) throws SQLException {
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     UPDATE communications SET read_at = COALESCE(read_at, CURRENT_TIMESTAMP)
                     WHERE communication_id = ? AND recipient_user_id = ? AND event_id IS NOT NULL
                     """)) {
            statement.setInt(1, noticeId); statement.setInt(2, userId);
            if (statement.executeUpdate() != 1) throw new IllegalArgumentException("Event notice not found for this user.");
        }
    }

}
