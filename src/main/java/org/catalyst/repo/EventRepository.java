package org.catalyst.repo;

import org.catalyst.model.Event.*;
import org.catalyst.model.communication.DeliveryResult;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class EventRepository {
    private static final String EVENT_COLUMNS = """
            e.*, (SELECT COUNT(*) FROM event_registrations r
                  WHERE r.event_id = e.event_id AND r.registration_status <> 'CANCELLED') AS reserved
            """;

    public void requireOrganizer(int userId) throws SQLException {
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id = u.user_id
                     JOIN roles r ON r.role_id = ur.role_id
                     WHERE u.user_id = ? AND u.status = 'ACTIVE' AND r.role_name = 'EVENT_ORGANIZER'
                     """)) {
            statement.setInt(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SecurityException("An active event organizer account is required.");
            }
        }
    }

    public int save(Event event) throws SQLException { return save(event, null); }

    public int save(Event event, Integer campaignId) throws SQLException {
        String type = event instanceof WorkshopEvent ? "WORKSHOP"
                : event instanceof FundraisingEvent ? "FUNDRAISER" : "GENERAL";
        EventDetails details = new EventDetails(event.getName(), event.getDescription(), event.getLocation(),
                event.getDate(), event.getStartTime(), event.getEndTime(), event.getCapacity(), event.getTicketPrice(),
                event instanceof WorkshopEvent workshop ? workshop.getInstructor() : "",
                event instanceof WorkshopEvent workshop ? workshop.getTopic() : "",
                event instanceof WorkshopEvent workshop ? workshop.getPrerequisiteSkills() : "",
                event instanceof FundraisingEvent fundraiser ? fundraiser.getFundraisingGoal() : 0f);
        try (Connection connection = DatabaseConnection.getInstance().openConnection()) {
            connection.setAutoCommit(false);
            try {
                checkCampaign(connection, campaignId);
                String sql = """
                        INSERT INTO events (name, description, location, starts_at, ends_at, capacity,
                            ticket_price, campaign_id, event_type, instructor, topic, prerequisite_skills, fundraising_goal)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING event_id
                        """;
                int id;
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    bind(statement, details, campaignId, type);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new SQLException("No event ID was returned.");
                        id = result.getInt("event_id");
                    }
                }
                connection.commit();
                return id;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    public boolean update(int id, EventDetails details) throws SQLException {
        return update(id, details, null, true);
    }

    public boolean update(int id, EventDetails details, Integer campaignId) throws SQLException {
        return update(id, details, campaignId, false);
    }

    private boolean update(int id, EventDetails details, Integer campaignId, boolean preserveCampaign)
            throws SQLException {
        try (Connection connection = DatabaseConnection.getInstance().openConnection()) {
            connection.setAutoCommit(false);
            try {
                ManagedEvent current = lockEvent(connection, id);
                if (current.status() != EventStatus.UPCOMING) {
                    throw new IllegalStateException("Only upcoming events can be edited.");
                }
                int seats = reservedSeats(connection, id);
                if (details.capacity() < seats) {
                    throw new IllegalArgumentException("Capacity cannot be less than " + seats + " reserved seats.");
                }
                Integer campaign = preserveCampaign ? current.campaignId() : campaignId;
                checkCampaign(connection, campaign);
                try (PreparedStatement statement = connection.prepareStatement("""
                        UPDATE events SET name = ?, description = ?, location = ?, starts_at = ?, ends_at = ?,
                            capacity = ?, ticket_price = ?, campaign_id = ?, event_type = ?, instructor = ?,
                            topic = ?, prerequisite_skills = ?, fundraising_goal = ? WHERE event_id = ?
                        """)) {
                    bind(statement, details, campaign, current.type());
                    statement.setInt(14, id);
                    statement.executeUpdate();
                }
                connection.commit();
                return true;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        }
    }

    public List<ManagedEvent> findAll() throws SQLException {
        List<ManagedEvent> events = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT " + EVENT_COLUMNS
                     + " FROM events e ORDER BY e.starts_at DESC, e.event_id DESC");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) events.add(read(result));
        }
        return events;
    }

    public List<EventSummary> findUpcoming() throws SQLException {
        List<EventSummary> events = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT event_id, name, location, starts_at, ticket_price FROM events
                     WHERE status = 'UPCOMING' ORDER BY starts_at, event_id
                     """); ResultSet result = statement.executeQuery()) {
            while (result.next()) events.add(new EventSummary(result.getInt("event_id"), result.getString("name"),
                    result.getString("location"), result.getObject("starts_at", LocalDateTime.class), result.getBigDecimal("ticket_price")));
        }
        return events;
    }

    public ManagedEvent findById(int id) throws SQLException {
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT " + EVENT_COLUMNS + " FROM events e WHERE e.event_id = ?")) {
            statement.setInt(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new IllegalArgumentException("Event not found: " + id);
                return read(result);
            }
        }
    }

    public List<EventCampaign> campaigns() throws SQLException {
        List<EventCampaign> choices = new ArrayList<>();
        choices.add(new EventCampaign(null, "No linked campaign"));
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT campaign_id, name FROM campaigns ORDER BY LOWER(name), campaign_id");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) choices.add(new EventCampaign(result.getInt(1), result.getString(2)));
        }
        return choices;
    }

    public void setStatus(int eventId, EventStatus status) throws SQLException {
        if (status == EventStatus.UPCOMING) throw new IllegalArgumentException("Choose Completed or Cancelled.");
        try (Connection connection = DatabaseConnection.getInstance().openConnection()) {
            connection.setAutoCommit(false);
            try {
                ManagedEvent current = lockEvent(connection, eventId);
                if (current.status() != EventStatus.UPCOMING) {
                    throw new IllegalStateException("Only upcoming events can change status.");
                }
                try (PreparedStatement statement = connection.prepareStatement("UPDATE events SET status = ? WHERE event_id = ?")) {
                    statement.setString(1, status.name()); statement.setInt(2, eventId); statement.executeUpdate();
                }
                String cancellation = status == EventStatus.CANCELLED
                        ? "UPDATE event_registrations SET registration_status = 'CANCELLED', cancelled_by_event = TRUE WHERE event_id = ? AND registration_status <> 'CANCELLED'"
                        : "UPDATE event_registrations SET registration_status = 'CANCELLED' WHERE event_id = ? AND registration_status = 'PENDING'";
                try (PreparedStatement statement = connection.prepareStatement(cancellation)) {
                    statement.setInt(1, eventId); statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception); throw exception;
            }
        }
    }

    public List<EventParticipant> participants(int eventId) throws SQLException {
        List<EventParticipant> participants = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT r.registration_id, u.user_id, u.name, u.email, u.contact_info,
                            COALESCE(u.preferred_channel, 'EMAIL') AS channel, u.status AS user_status,
                            r.registration_status, r.ticket_reference, r.cancelled_by_event,
                            COALESCE(a.attended, FALSE) AS attended
                     FROM event_registrations r JOIN users u ON u.user_id = r.user_id
                     LEFT JOIN attendance a ON a.registration_id = r.registration_id
                     WHERE r.event_id = ? ORDER BY LOWER(u.name), r.registration_id
                     """)) {
            statement.setInt(1, eventId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) participants.add(new EventParticipant(result.getInt("registration_id"),
                        result.getInt("user_id"), result.getString("name"), result.getString("email"),
                        result.getString("contact_info"), result.getString("channel"), "ACTIVE".equals(result.getString("user_status")),
                        result.getString("registration_status"), result.getString("ticket_reference"),
                        result.getBoolean("attended"), result.getBoolean("cancelled_by_event")));
            }
        }
        return participants;
    }

    public void markAttended(int eventId, int registrationId) throws SQLException {
        try (Connection connection = DatabaseConnection.getInstance().openConnection()) {
            connection.setAutoCommit(false);
            try {
                ManagedEvent event = lockEvent(connection, eventId);
                if (event.status() == EventStatus.CANCELLED) throw new IllegalStateException("Cancelled events cannot record attendance.");
                try (PreparedStatement statement = connection.prepareStatement("""
                        SELECT registration_status FROM event_registrations
                        WHERE registration_id = ? AND event_id = ? FOR UPDATE
                        """)) {
                    statement.setInt(1, registrationId); statement.setInt(2, eventId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next() || !"CONFIRMED".equals(result.getString(1))) {
                            throw new IllegalStateException("Attendance requires a confirmed registration for this event.");
                        }
                    }
                }
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO attendance (registration_id, attended) VALUES (?, TRUE)
                        ON CONFLICT (registration_id) DO UPDATE SET attended = TRUE, recorded_at = CURRENT_TIMESTAMP
                        """)) {
                    statement.setInt(1, registrationId); statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception); throw exception;
            }
        }
    }

    public int beginNotice(int eventId, EventParticipant recipient, String subject, String body) throws SQLException {
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO communications (event_id, recipient_user_id, channel, subject, message_content, sending_status)
                     VALUES (?, ?, ?, ?, ?, 'PENDING') RETURNING communication_id
                     """)) {
            statement.setInt(1, eventId); statement.setInt(2, recipient.userId());
            statement.setString(3, recipient.preferredChannel().toUpperCase(java.util.Locale.ROOT));
            statement.setString(4, subject); statement.setString(5, body);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("Could not record the notice attempt.");
                return result.getInt(1);
            }
        }
    }

    public void finishNotice(int noticeId, DeliveryResult result) throws SQLException {
        try (Connection connection = DatabaseConnection.getInstance().openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     UPDATE communications SET sending_status = ?, error_message = ? WHERE communication_id = ?
                     """)) {
            statement.setString(1, result.getStatus()); statement.setString(2, result.getErrorMessage());
            statement.setInt(3, noticeId); statement.executeUpdate();
        }
    }

    private ManagedEvent lockEvent(Connection connection, int id) throws SQLException {
        // Counts are read in a separate statement after acquiring the event lock.
        try (PreparedStatement statement = connection.prepareStatement("SELECT e.*, 0 AS reserved FROM events e WHERE event_id = ? FOR UPDATE")) {
            statement.setInt(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new IllegalArgumentException("Event not found: " + id);
                return read(result);
            }
        }
    }

    private int reservedSeats(Connection connection, int id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM event_registrations WHERE event_id = ? AND registration_status <> 'CANCELLED'")) {
            statement.setInt(1, id);
            try (ResultSet result = statement.executeQuery()) { result.next(); return result.getInt(1); }
        }
    }

    private ManagedEvent read(ResultSet result) throws SQLException {
        LocalDateTime start = result.getObject("starts_at", LocalDateTime.class);
        LocalDateTime end = result.getObject("ends_at", LocalDateTime.class);
        EventDetails details = new EventDetails(result.getString("name"), result.getString("description"),
                result.getString("location"), Date.valueOf(start.toLocalDate()), Time.valueOf(start.toLocalTime()),
                Time.valueOf(end.toLocalTime()), result.getInt("capacity"), result.getFloat("ticket_price"),
                result.getString("instructor"), result.getString("topic"), result.getString("prerequisite_skills"),
                result.getFloat("fundraising_goal"));
        return new ManagedEvent(result.getInt("event_id"), result.getString("event_type"), details,
                (Integer) result.getObject("campaign_id"), EventStatus.valueOf(result.getString("status")), result.getInt("reserved"));
    }

    private void bind(PreparedStatement statement, EventDetails details, Integer campaign, String type) throws SQLException {
        var date = new Date(details.date().getTime()).toLocalDate();
        statement.setString(1, details.name().trim()); statement.setString(2, details.description());
        statement.setString(3, details.location().trim());
        statement.setObject(4, date.atTime(details.startTime().toLocalTime()));
        statement.setObject(5, date.atTime(details.endTime().toLocalTime())); statement.setInt(6, details.capacity());
        statement.setBigDecimal(7, new BigDecimal(Float.toString(details.ticketPrice())));
        statement.setObject(8, campaign, Types.INTEGER); statement.setString(9, type);
        statement.setString(10, "WORKSHOP".equals(type) ? details.instructor() : null);
        statement.setString(11, "WORKSHOP".equals(type) ? details.topic() : null);
        statement.setString(12, "WORKSHOP".equals(type) ? details.prerequisiteSkills() : null);
        statement.setBigDecimal(13, "FUNDRAISER".equals(type)
                ? new BigDecimal(Float.toString(details.fundraisingGoal())) : null);
    }

    private void checkCampaign(Connection connection, Integer campaign) throws SQLException {
        if (campaign == null) return;
        try (PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM campaigns WHERE campaign_id = ? FOR KEY SHARE")) {
            statement.setInt(1, campaign);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new IllegalArgumentException("The selected campaign no longer exists.");
            }
        }
    }

    private void rollback(Connection connection, Exception original) {
        try { connection.rollback(); } catch (SQLException exception) { original.addSuppressed(exception); }
    }
}
