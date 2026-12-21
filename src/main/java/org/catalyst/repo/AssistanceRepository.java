package org.catalyst.repo;

import org.catalyst.model.assistance.AssistanceFactory;
import org.catalyst.model.assistance.AssistanceRecord;
import org.catalyst.model.assistance.AssistanceStatus;
import org.catalyst.model.assistance.ImpactEvaluation;
import org.catalyst.model.assistance.InKindAssistance;
import org.catalyst.model.assistance.MonetaryAssistance;
import org.catalyst.model.Event.EventSummary;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class AssistanceRepository {

    private static final String SELECT_RECORDS = """
            SELECT a.assistance_id,
                   a.assistance_date,
                   a.status,
                   a.event_id,
                   e.name AS event_name,
                   a.assistance_type,
                   a.amount,
                   a.quantity,
                   a.unit,
                   a.description,
                   a.notes,
                   b.beneficiary_id,
                   b.beneficiary_reference,
                   b.name AS beneficiary_name,
                   c.category_name
            FROM assistance_distributions a
            JOIN beneficiaries b
                ON b.beneficiary_id = a.beneficiary_id
            JOIN assistance_categories c
                ON c.category_id = a.category_id
            LEFT JOIN events e
                ON e.event_id = a.event_id
            """;

    private final AssistanceFactory factory =
            new AssistanceFactory();

    public record EventAssistanceRow(
            int assistanceId,
            int beneficiaryId,
            String beneficiaryReference,
            String beneficiaryName,
            LocalDate deliveryDate,
            String category,
            String summary,
            AssistanceStatus status) {
    }

    public void create(
            int beneficiaryID,
            AssistanceRecord record) throws SQLException {

        create(beneficiaryID, record, null);
    }

    public void create(
            int beneficiaryID,
            AssistanceRecord record,
            Integer campaignID) throws SQLException {

        requirePositiveID(beneficiaryID);

        if (campaignID != null) {
            requirePositiveID(campaignID);
        }

        String type = validateNewRecord(record);

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        int categoryID =
                findCategoryID(connection, record.getCategory());

        String sql = """
                INSERT INTO assistance_distributions (
                    beneficiary_id,
                    category_id,
                    campaign_id,
                    event_id,
                    assistance_type,
                    amount,
                    quantity,
                    unit,
                    description,
                    notes,
                    status
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING')
                RETURNING assistance_id
                """;

        int generatedID;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, beneficiaryID);
            statement.setInt(2, categoryID);

            if (campaignID == null) {
                statement.setNull(3, Types.INTEGER);
            } else {
                statement.setInt(3, campaignID);
            }

            if (record.getEventID() == null) {
                statement.setNull(4, Types.INTEGER);
            } else {
                statement.setInt(4, record.getEventID());
            }
            statement.setString(5, type);

            if (record instanceof MonetaryAssistance monetary) {
                statement.setBigDecimal(6, monetary.getAmount());

                statement.setNull(7, Types.NUMERIC);
                statement.setNull(8, Types.VARCHAR);
                statement.setNull(9, Types.VARCHAR);
            } else {
                InKindAssistance inKind =
                        (InKindAssistance) record;

                statement.setNull(6, Types.NUMERIC);
                statement.setBigDecimal(
                        7,
                        BigDecimal.valueOf(inKind.getQuantity())
                );
                statement.setString(8, inKind.getUnit());
                statement.setString(9, inKind.getItemDescription());
            }

            statement.setString(10, record.getNotes());

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException(
                            "The database did not return an assistance ID."
                    );
                }

                generatedID = result.getInt("assistance_id");
            }
        }

        record.setRecordID(generatedID);
    }

    public Optional<AssistanceRecord> findById(int recordID)
            throws SQLException {

        requirePositiveID(recordID);

        String sql = SELECT_RECORDS
                + " WHERE a.assistance_id = ?";

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, recordID);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }

                return Optional.of(mapAssistance(result));
            }
        }
    }

    public Optional<AssistanceRecord> findByIdForBeneficiary(
            int recordID,
            int beneficiaryID) throws SQLException {

        requirePositiveID(recordID);
        requirePositiveID(beneficiaryID);

        String sql = SELECT_RECORDS + """
                 WHERE a.assistance_id = ?
                   AND a.beneficiary_id = ?
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, recordID);
            statement.setInt(2, beneficiaryID);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }

                return Optional.of(mapAssistance(result));
            }
        }
    }

    public void approvePending(int recordID, int beneficiaryID)
            throws SQLException {
        updatePendingStatus(recordID, beneficiaryID, "APPROVED");
    }

    public void rejectPending(int recordID, int beneficiaryID)
            throws SQLException {
        updatePendingStatus(recordID, beneficiaryID, "REJECTED");
    }

    public void confirmDelivery(
            int recordID,
            int beneficiaryID,
            LocalDate deliveryDate,
            String confirmation) throws SQLException {

        requirePositiveID(recordID);
        requirePositiveID(beneficiaryID);

        if (deliveryDate == null) {
            throw new IllegalArgumentException("Choose a delivery date.");
        }
        if (confirmation == null || confirmation.isBlank()) {
            throw new IllegalArgumentException("A delivery confirmation is required.");
        }

        String sql = """
                UPDATE assistance_distributions
                SET status = 'DISTRIBUTED',
                    assistance_date = ?,
                    distribution_confirmation = ?
                WHERE assistance_id = ?
                  AND beneficiary_id = ?
                  AND status = 'APPROVED'
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setObject(1, deliveryDate);
            statement.setString(2, confirmation);
            statement.setInt(3, recordID);
            statement.setInt(4, beneficiaryID);

            if (statement.executeUpdate() != 1) {
                throw staleAssistanceRecord();
            }
        }
    }

    public void saveEvaluation(
            int recordID,
            int beneficiaryID,
            AssistanceStatus expectedStatus,
            ImpactEvaluation evaluation) throws SQLException {

        requirePositiveID(recordID);
        requirePositiveID(beneficiaryID);

        if (expectedStatus != AssistanceStatus.DISTRIBUTED
                && expectedStatus != AssistanceStatus.EVALUATED) {
            throw new IllegalArgumentException(
                    "Only distributed assistance can be evaluated."
            );
        }
        if (evaluation == null || evaluation.evaluationID() != 0) {
            throw new IllegalArgumentException(
                    "Provide a new impact evaluation."
            );
        }

        String sql = """
                WITH updated_assistance AS (
                    UPDATE assistance_distributions
                    SET status = CASE
                        WHEN status = 'DISTRIBUTED' THEN 'EVALUATED'
                        ELSE status
                    END
                    WHERE assistance_id = ?
                      AND beneficiary_id = ?
                      AND status = ?
                    RETURNING assistance_id
                )
                INSERT INTO impact_evaluations (
                    assistance_id,
                    evaluation_date,
                    impact_score,
                    outcome,
                    feedback,
                    follow_up_required
                )
                SELECT assistance_id, ?, ?, ?, ?, ?
                FROM updated_assistance
                RETURNING evaluation_id
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, recordID);
            statement.setInt(2, beneficiaryID);
            statement.setString(3, expectedStatus.name());
            statement.setObject(4, evaluation.evaluationDate());
            statement.setInt(5, evaluation.impactScore());
            statement.setString(6, evaluation.outcome());
            statement.setString(7, evaluation.feedback());
            statement.setBoolean(8, evaluation.followUpRequired());

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw staleAssistanceRecord();
                }
            }
        }
    }

    public List<ImpactEvaluation> findEvaluations(
            int recordID,
            int beneficiaryID) throws SQLException {

        requirePositiveID(recordID);
        requirePositiveID(beneficiaryID);

        String sql = """
                SELECT e.evaluation_id,
                       e.evaluation_date,
                       e.impact_score,
                       e.outcome,
                       e.feedback,
                       e.follow_up_required
                FROM impact_evaluations e
                JOIN assistance_distributions a
                    ON a.assistance_id = e.assistance_id
                WHERE e.assistance_id = ?
                  AND a.beneficiary_id = ?
                ORDER BY e.evaluation_date DESC, e.evaluation_id DESC
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        List<ImpactEvaluation> evaluations = new ArrayList<>();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, recordID);
            statement.setInt(2, beneficiaryID);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    evaluations.add(new ImpactEvaluation(
                            result.getInt("evaluation_id"),
                            result.getDate("evaluation_date").toLocalDate(),
                            result.getInt("impact_score"),
                            result.getString("outcome"),
                            result.getString("feedback"),
                            result.getBoolean("follow_up_required")
                    ));
                }
            }
        }

        return List.copyOf(evaluations);
    }

    public List<EventSummary> findEventsWithAssistance()
            throws SQLException {

        String sql = """
                SELECT DISTINCT e.event_id,
                                e.name,
                                e.location,
                                e.starts_at,
                                e.ticket_price
                FROM events e
                JOIN assistance_distributions a
                    ON a.event_id = e.event_id
                ORDER BY e.starts_at DESC, e.event_id DESC
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        List<EventSummary> events = new ArrayList<>();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                events.add(new EventSummary(
                        result.getInt("event_id"),
                        result.getString("name"),
                        result.getString("location"),
                        result.getTimestamp("starts_at").toLocalDateTime(),
                        result.getBigDecimal("ticket_price")
                ));
            }
        }

        return List.copyOf(events);
    }

    public List<EventAssistanceRow> findByEventId(int eventID)
            throws SQLException {

        requirePositiveID(eventID);

        String sql = SELECT_RECORDS + """
                 WHERE a.event_id = ?
                 ORDER BY a.created_date DESC, a.assistance_id DESC
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        List<EventAssistanceRow> records = new ArrayList<>();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, eventID);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    AssistanceRecord record = mapAssistance(result);
                    records.add(new EventAssistanceRow(
                            record.getRecordID(),
                            result.getInt("beneficiary_id"),
                            result.getString("beneficiary_reference"),
                            result.getString("beneficiary_name"),
                            record.getDate(),
                            record.getCategory(),
                            record.getSummary(),
                            record.getStatus()
                    ));
                }
            }
        }

        return List.copyOf(records);
    }

    public List<AssistanceRecord> findByBeneficiaryId(
            int beneficiaryID) throws SQLException {

        requirePositiveID(beneficiaryID);

        String sql = SELECT_RECORDS + """
                 WHERE a.beneficiary_id = ?
                 ORDER BY a.created_date DESC, a.assistance_id DESC
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        List<AssistanceRecord> history = new ArrayList<>();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, beneficiaryID);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    history.add(mapAssistance(result));
                }
            }
        }

        return List.copyOf(history);
    }

    public String appendNote(int recordID, String notes)
            throws SQLException {

        requirePositiveID(recordID);

        String cleanNotes = notes == null ? "" : notes.trim();

        if (cleanNotes.isBlank()) {
            throw new IllegalArgumentException(
                    "Enter a follow-up note."
            );
        }

        String sql = """
                UPDATE assistance_distributions
                SET notes = concat_ws(chr(10), nullif(notes, ''), ?)
                WHERE assistance_id = ?
                RETURNING notes
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, cleanNotes);
            statement.setInt(2, recordID);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalArgumentException(
                            "The assistance record does not exist."
                    );
                }

                return result.getString("notes");
            }
        }
    }

    private int findCategoryID(
            Connection connection,
            String category) throws SQLException {

        String sql = """
                SELECT category_id
                FROM assistance_categories
                WHERE category_name = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, category);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalArgumentException(
                            "Choose an existing assistance category: "
                                    + category
                    );
                }

                return result.getInt("category_id");
            }
        }
    }

    private void updatePendingStatus(
            int recordID,
            int beneficiaryID,
            String nextStatus) throws SQLException {

        requirePositiveID(recordID);
        requirePositiveID(beneficiaryID);

        String sql = """
                UPDATE assistance_distributions
                SET status = ?
                WHERE assistance_id = ?
                  AND beneficiary_id = ?
                  AND status = 'PENDING'
                """;

        Connection connection =
                DatabaseConnection.getInstance().getConnection();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, nextStatus);
            statement.setInt(2, recordID);
            statement.setInt(3, beneficiaryID);

            if (statement.executeUpdate() != 1) {
                throw staleAssistanceRecord();
            }
        }
    }

    private IllegalStateException staleAssistanceRecord() {
        return new IllegalStateException(
                "This assistance record has changed. Refresh and try again."
        );
    }

    private AssistanceRecord mapAssistance(ResultSet result)
            throws SQLException {

        try {
            AssistanceStatus status = AssistanceStatus.valueOf(result.getString("status"));
            AssistanceRecord record = factory.restoreAssistance(
                    result.getString("assistance_type"), status
            );

            record.setRecordID(result.getInt("assistance_id"));
            record.setEventID(result.getObject("event_id", Integer.class));
            record.setEventName(result.getString("event_name"));

            var date = result.getDate("assistance_date");
            if (date != null) {
                record.setDate(date.toLocalDate());
            }

            record.setCategory(result.getString("category_name"));
            record.setNotes(result.getString("notes"));

            if (record instanceof MonetaryAssistance monetary) {
                monetary.setAmount(result.getBigDecimal("amount"));
            } else {
                BigDecimal quantity =
                        result.getBigDecimal("quantity");

                if (quantity == null) {
                    throw new SQLException(
                            "The saved in-kind record has no quantity."
                    );
                }

                ((InKindAssistance) record).setItemDetails(
                        result.getString("description"),
                        quantity.intValueExact(),
                        result.getString("unit")
                );
            }

            return record;

        } catch (IllegalArgumentException
                 | IllegalStateException
                 | ArithmeticException exception) {

            throw new SQLException(
                    "The saved assistance record cannot be mapped "
                            + "to the current model.",
                    exception
            );
        }
    }

    private String validateNewRecord(AssistanceRecord record) {
        if (record == null || record.getRecordID() != 0) {
            throw new IllegalArgumentException(
                    "Provide a new record without an assigned ID."
            );
        }

        if (record.getStatus() != AssistanceStatus.PENDING || record.getDate() != null) {
            throw new IllegalArgumentException("Provide a pending record without a delivery date.");
        }

        if (record.getCategory() == null || record.getCategory().isBlank()) {
            throw new IllegalArgumentException("Choose an assistance category.");
        }

        if (record instanceof MonetaryAssistance monetary) {
            if (monetary.getAmount() == null) {
                throw new IllegalArgumentException(
                        "Set the monetary assistance amount."
                );
            }

            return "MONETARY";
        }

        if (record instanceof InKindAssistance inKind) {
            if (inKind.getItemDescription() == null
                    || inKind.getUnit() == null
                    || inKind.getQuantity() <= 0) {

                throw new IllegalArgumentException(
                        "Set the in-kind assistance details."
                );
            }

            if (inKind.getQuantity() > 999_999_999) {
                throw new IllegalArgumentException(
                        "Quantity exceeds the database's capacity."
                );
            }

            return "IN_KIND";
        }

        throw new IllegalArgumentException(
                "Unsupported assistance record type."
        );
    }

    private void requirePositiveID(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException(
                    "The ID must be positive."
            );
        }
    }
}
