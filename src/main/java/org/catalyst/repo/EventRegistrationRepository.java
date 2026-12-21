package org.catalyst.repo;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.catalyst.model.payment.PaymentMethod;
import org.catalyst.model.payment.PaymentResult;
import org.catalyst.model.payment.PaymentStatus;

public final class EventRegistrationRepository {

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

}
