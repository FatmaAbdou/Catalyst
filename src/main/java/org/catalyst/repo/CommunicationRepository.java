
package org.catalyst.repo;

import org.catalyst.model.communication.DatabaseRecipient;
import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.communication.Message;
import org.catalyst.model.communication.PublicPost;
import org.catalyst.model.communication.Recipient;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Database operations for communication recipients, attempts, and scoped history. */
public class CommunicationRepository {

    /** Loads active users, optionally restricted to a role. */
    public List<Recipient> findRecipientsByRole(String role) throws SQLException {
        String sql = """
                SELECT DISTINCT u.user_id, u.name, u.email, u.contact_info, u.preferred_channel
                FROM users u
                LEFT JOIN user_roles ur ON ur.user_id = u.user_id
                LEFT JOIN roles r ON r.role_id = ur.role_id
                WHERE u.status = 'ACTIVE'
                  AND (? IS NULL OR LOWER(r.role_name) = LOWER(?))
                ORDER BY u.name, u.email
                """;
        List<Recipient> recipients = new ArrayList<>();
        String cleanRole = role == null || role.isBlank() ? null : role.trim();

        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, cleanRole);
            statement.setString(2, cleanRole);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String contactInfo = result.getString("contact_info");
                    String phone = contactInfo != null && contactInfo.matches("\\+?[0-9]{7,15}")
                            ? contactInfo : null;
                    String preferred = result.getString("preferred_channel");
                    if (preferred == null || preferred.isBlank()) preferred = "EMAIL";
                    recipients.add(new DatabaseRecipient(
                            result.getInt("user_id"), result.getString("name"),
                            result.getString("email"), phone, preferred.toLowerCase(), true));
                }
            }
        }
        return recipients;
    }

    /** Persists one recipient attempt; all attempts in one broadcast share a UUID. */
    public int save(Message message, DeliveryResult delivery, Integer retryOfCommunicationId,
                    int senderUserId, UUID broadcastId) throws SQLException {
        String sql = """
                INSERT INTO communications (
                    recipient_user_id, recipient_donor_id, recipient_beneficiary_id,
                    sender_user_id, broadcast_id, channel, message_content, sending_status,
                    subject, error_message, retry_of_communication_id
                ) VALUES (?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            Recipient recipient = message.getRecipients().isEmpty() ? null : message.getRecipients().get(0);
            if (recipient == null || recipient.getId() <= 0) statement.setNull(1, Types.INTEGER);
            else statement.setInt(1, recipient.getId());
            if (recipient == null || recipient.getBeneficiaryId() <= 0) statement.setNull(2, Types.INTEGER);
            else statement.setInt(2, recipient.getBeneficiaryId());
            if (senderUserId > 0) statement.setInt(3, senderUserId);
            else statement.setNull(3, Types.INTEGER);
            if (broadcastId == null) statement.setNull(4, Types.OTHER);
            else statement.setObject(4, broadcastId);

            String channel = delivery.getChannel();
            statement.setString(5, channel == null || channel.isBlank() ? "SYSTEM" : channel.toUpperCase());
            statement.setString(6, message.getBody());
            String persistedStatus = "SIMULATED".equalsIgnoreCase(delivery.getStatus())
                    ? "SENT" : delivery.getStatus().toUpperCase();
            statement.setString(7, persistedStatus);
            statement.setString(8, message.getSubject());
            statement.setString(9, delivery.getErrorMessage());
            if (retryOfCommunicationId == null) statement.setNull(10, Types.INTEGER);
            else statement.setInt(10, retryOfCommunicationId);

            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        throw new SQLException("The database did not return a communication ID.");
    }

    /** Public posts are organization content, so every signed-in user can read them. */
    public List<PublicPost> findPublicPosts() throws SQLException {
        String sql = """
                SELECT c.communication_id, c.channel, c.subject, c.message_content,
                       c.sent_at, sender.name AS sender_name
                FROM communications c
                LEFT JOIN users sender ON sender.user_id = c.sender_user_id
                WHERE c.recipient_user_id IS NULL
                  AND c.recipient_donor_id IS NULL
                  AND c.recipient_beneficiary_id IS NULL
                  AND c.channel IN ('FACEBOOK', 'INSTAGRAM')
                  AND c.sending_status = 'SENT'
                ORDER BY c.sent_at DESC, c.communication_id DESC
                """;
        List<PublicPost> posts = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                posts.add(new PublicPost(
                        result.getInt("communication_id"),
                        result.getString("channel"),
                        result.getString("subject"),
                        result.getString("message_content"),
                        result.getString("sender_name"),
                        result.getTimestamp("sent_at").toLocalDateTime().toString()));
            }
        }
        return List.copyOf(posts);
    }

    /**
     * Sender sees every attempt they initiated; recipients see only the latest attempt
     * in each retry chain; administrators can request the organization-wide view.
     */
    public List<DeliveryResult> findHistory(int userId, boolean administrator) throws SQLException {
        if (userId <= 0) throw new SQLException("A signed-in user is required to view communication history.");

        String sql = """
                SELECT c.communication_id, c.channel, c.sending_status,
                       c.recipient_user_id, c.recipient_beneficiary_id,
                       COALESCE(recipient.name, beneficiary.name) AS recipient_name,
                       COALESCE(recipient.email, beneficiary.contact_info) AS recipient_email,
                       c.sender_user_id, sender.name AS sender_name,
                       sender.email AS sender_email,
                       c.sent_at, c.error_message, c.subject, c.message_content,
                       CASE
                           WHEN c.sender_user_id = ? THEN 'SENT'
                           WHEN c.recipient_user_id = ? THEN 'RECEIVED'
                           ELSE 'ORGANIZATION'
                       END AS history_direction
                FROM communications c
                LEFT JOIN users recipient ON recipient.user_id = c.recipient_user_id
                LEFT JOIN beneficiaries beneficiary ON beneficiary.beneficiary_id = c.recipient_beneficiary_id
                LEFT JOIN users sender ON sender.user_id = c.sender_user_id
                WHERE (? = TRUE
                       OR c.sender_user_id = ?
                       OR (
                           c.recipient_user_id = ?
                           AND c.sending_status = 'SENT'
                           AND NOT EXISTS (
                               SELECT 1
                               FROM communications retry
                               WHERE retry.retry_of_communication_id = c.communication_id
                           )
                       ))
                ORDER BY c.sent_at DESC, c.communication_id DESC
                """;

        List<DeliveryResult> history = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            statement.setInt(2, userId);
            statement.setBoolean(3, administrator);
            statement.setInt(4, userId);
            statement.setInt(5, userId);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    int recipientId = result.getInt("recipient_user_id");
                    boolean noUserRecipient = result.wasNull();
                    int beneficiaryId = result.getInt("recipient_beneficiary_id");
                    boolean noBeneficiaryRecipient = result.wasNull();
                    boolean noRecipient = noUserRecipient && noBeneficiaryRecipient;
                    String recipientName = result.getString("recipient_name");
                    String senderName = result.getString("sender_name");
                    String direction = result.getString("history_direction");

                    Recipient recipient = noRecipient ? null : new DatabaseRecipient(
                            noUserRecipient ? 0 : recipientId, recipientName, result.getString("recipient_email"),
                            null, null, true);
                    DeliveryResult entry = new DeliveryResult(
                            result.getString("sending_status"), result.getString("channel"),
                            recipient, result.getString("error_message"));
                    entry.setTimestamp(result.getTimestamp("sent_at").toLocalDateTime().toString());
                    entry.setDirection(direction);
                    entry.setCommunicationId(result.getInt("communication_id"));
                    entry.setSender(senderName);
                    entry.setSubject(result.getString("subject"));
                    entry.setMessageBody(result.getString("message_content"));

                    if ("SENT".equals(direction)) {
                        entry.setCounterparty(noRecipient ? "Public post" : recipientName);
                        entry.setCounterpartyEmail(result.getString("recipient_email"));
                    } else if ("RECEIVED".equals(direction)) {
                        entry.setCounterparty(senderName == null ? "Unknown sender" : senderName);
                        entry.setCounterpartyEmail(result.getString("sender_email"));
                    } else {
                        String left = senderName == null ? "Unknown sender" : senderName;
                        String right = noRecipient ? "Public post" : recipientName;
                        entry.setCounterparty(left + " → " + right);
                        entry.setCounterpartyEmail("");
                    }
                    history.add(entry);
                }
            }
        }
        return history;
    }
}
