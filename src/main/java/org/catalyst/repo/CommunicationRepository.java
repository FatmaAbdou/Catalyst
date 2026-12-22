package org.catalyst.repo;

import org.catalyst.model.communication.DatabaseRecipient;
import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.communication.Message;
import org.catalyst.model.communication.Recipient;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Database operations for communication recipients and delivery history.
 */
public class CommunicationRepository {

    /**
     * Loads all active users, optionally filtered by their role.
     * The returned IDs are user IDs, which are used by communications.
     */
    public List<Recipient> findRecipientsByRole(String role) throws SQLException {
        String sql = """
                SELECT DISTINCT
                    u.user_id,
                    u.name,
                    u.email,
                    u.contact_info
                FROM users u
                JOIN user_roles ur ON ur.user_id = u.user_id
                JOIN roles r ON r.role_id = ur.role_id
                WHERE u.status = 'ACTIVE'
                  AND (? IS NULL OR LOWER(r.role_name) = LOWER(?))
                ORDER BY u.name
                """;

        List<Recipient> recipients = new ArrayList<>();

        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, role == null || role.isBlank() ? null : role.trim());
            statement.setString(2, role == null || role.isBlank() ? null : role.trim());

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String contactInfo = result.getString("contact_info");

                    // The current schema does not have a dedicated phone column.
                    // Do not treat arbitrary contact information as a phone number.
                    String phone = contactInfo != null
                            && contactInfo.matches("\\+?[0-9]{7,15}")
                            ? contactInfo : null;

                    recipients.add(new DatabaseRecipient(
                            result.getInt("user_id"),
                            result.getString("name"),
                            result.getString("email"),
                            phone,
                            "email",
                            true
                    ));
                }
            }
        }

        return recipients;
    }

    /**
     * Saves one delivery attempt. A broadcast calls this once per recipient.
     *
     * @return generated communication ID
     */
    public int save(
            Message message,
            DeliveryResult delivery,
            Integer retryOfCommunicationId
    ) throws SQLException {

        String sql = """
                INSERT INTO communications (
                    recipient_user_id,
                    recipient_donor_id,
                    recipient_beneficiary_id,
                    channel,
                    message_content,
                    sending_status,
                    subject,
                    error_message,
                    retry_of_communication_id
                )
                VALUES (?, NULL, NULL, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            Recipient recipient = message.getRecipients().isEmpty()
                    ? null : message.getRecipients().get(0);

            if (recipient == null) {
                statement.setNull(1, java.sql.Types.INTEGER);
            } else {
                statement.setInt(1, recipient.getId());
            }

            statement.setString(2, delivery.getChannel().toUpperCase());
            statement.setString(3, message.getBody());
            statement.setString(4, delivery.getStatus());
            statement.setString(5, message.getSubject());
            statement.setString(6, delivery.getErrorMessage());

            if (retryOfCommunicationId == null) {
                statement.setNull(7, java.sql.Types.INTEGER);
            } else {
                statement.setInt(7, retryOfCommunicationId);
            }

            statement.executeUpdate();

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        }

        throw new SQLException("The database did not return a communication ID.");
    }

    /**
     * Loads delivery history, optionally filtered by recipient ID.
     */
    public List<DeliveryResult> findHistory(int recipientId) throws SQLException {
        String sql = """
                SELECT c.communication_id,
                       c.channel,
                       c.sending_status,
                       c.recipient_user_id,
                       COALESCE(u.name, 'Public post') AS recipient_name,
                       c.sent_at,
                       c.error_message
                FROM communications c
                LEFT JOIN users u ON u.user_id = c.recipient_user_id
                WHERE (? <= 0 OR c.recipient_user_id = ?)
                ORDER BY c.sent_at DESC
                """;

        List<DeliveryResult> history = new ArrayList<>();

        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, recipientId);
            statement.setInt(2, recipientId);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    int recipientIdValue = result.getInt("recipient_user_id");
                    boolean noRecipient = result.wasNull();

                    DeliveryResult entry = new DeliveryResult(
                            result.getString("sending_status"),
                            result.getString("channel"),
                            noRecipient ? null : new DatabaseRecipient(
                                    recipientIdValue,
                                    result.getString("recipient_name"),
                                    null,
                                    null,
                                    null,
                                    true
                            ),
                            result.getString("error_message")
                    );

                    history.add(entry);
                }
            }
        }

        return history;
    }
}