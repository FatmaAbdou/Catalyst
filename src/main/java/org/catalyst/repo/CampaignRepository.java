package org.catalyst.repo;

import org.catalyst.model.admin.CampaignDetails;
import org.catalyst.model.admin.CampaignStatus;
import org.catalyst.model.admin.CampaignSummary;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class CampaignRepository {
    public List<CampaignSummary> list() throws SQLException {
        String sql = """
                SELECT c.campaign_id, c.name, c.description, c.category_id, ac.category_name,
                       c.start_date, c.end_date, c.fundraising_target, c.status
                FROM campaigns c
                JOIN assistance_categories ac ON ac.category_id = c.category_id
                ORDER BY c.start_date DESC, lower(c.name), c.campaign_id
                """;
        List<CampaignSummary> campaigns = new ArrayList<>();
        try (var statement = connection().prepareStatement(sql); var result = statement.executeQuery()) {
            while (result.next()) {
                campaigns.add(new CampaignSummary(result.getInt("campaign_id"), result.getString("name"),
                        result.getString("description"), result.getInt("category_id"),
                        result.getString("category_name"), result.getObject("start_date", LocalDate.class),
                        result.getObject("end_date", LocalDate.class), result.getBigDecimal("fundraising_target"),
                        CampaignStatus.valueOf(result.getString("status"))));
            }
        }
        return campaigns;
    }

    public void create(CampaignDetails details) throws SQLException {
        String sql = """
                INSERT INTO campaigns (name, description, start_date, end_date, fundraising_target, category_id)
                SELECT ?, ?, ?, ?, ?, category_id
                FROM assistance_categories WHERE category_id = ? AND active FOR SHARE
                """;
        try (var statement = connection().prepareStatement(sql)) {
            bindDetails(statement, details);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("Choose an active assistance category.");
            }
        }
    }

    public void update(int id, CampaignDetails details, CampaignStatus previous, CampaignStatus next) throws SQLException {
        // A retired category can remain linked to an existing campaign.
        String sql = """
                WITH chosen_category AS MATERIALIZED (
                    SELECT category_id, active FROM assistance_categories WHERE category_id = ? FOR SHARE
                )
                UPDATE campaigns c SET name = ?, description = ?, start_date = ?, end_date = ?,
                      fundraising_target = ?, category_id = ac.category_id, status = ?
                FROM chosen_category ac
                WHERE c.campaign_id = ? AND c.status = ?
                  AND (ac.active OR ac.category_id = c.category_id)
                """;
        try (var statement = connection().prepareStatement(sql)) {
            statement.setInt(1, details.categoryId());
            statement.setString(2, details.name());
            statement.setString(3, details.description());
            statement.setObject(4, details.startDate());
            statement.setObject(5, details.endDate());
            statement.setBigDecimal(6, details.fundraisingTarget());
            statement.setString(7, next.name());
            statement.setInt(8, id);
            statement.setString(9, previous.name());
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("The campaign or category changed. Refresh and choose an available category.");
            }
        }
    }

    public void deleteDraft(int id) throws SQLException {
        Connection connection = connection();
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            // Lock before checking dependents because their foreign keys use ON DELETE SET NULL.
            try (var statement = connection.prepareStatement("""
                    SELECT 1 FROM campaigns WHERE campaign_id = ? AND status = 'DRAFT' FOR UPDATE
                    """)) {
                statement.setInt(1, id);
                try (var result = statement.executeQuery()) {
                    if (!result.next()) {
                        throw new IllegalArgumentException("Only a draft campaign can be deleted.");
                    }
                }
            }

            try (var statement = connection.prepareStatement("""
                    DELETE FROM campaigns c WHERE c.campaign_id = ?
                      AND NOT EXISTS (SELECT 1 FROM donations d WHERE d.campaign_id = c.campaign_id)
                      AND NOT EXISTS (SELECT 1 FROM events e WHERE e.campaign_id = c.campaign_id)
                      AND NOT EXISTS (SELECT 1 FROM volunteer_tasks t WHERE t.campaign_id = c.campaign_id)
                      AND NOT EXISTS (SELECT 1 FROM assistance_distributions a WHERE a.campaign_id = c.campaign_id)
                    """)) {
                statement.setInt(1, id);
                if (statement.executeUpdate() != 1) {
                    throw new IllegalArgumentException("This draft is linked to other records and cannot be deleted.");
                }
            }
            connection.commit();
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.rollback();
            } catch (SQLException rollbackException) {
                exception.addSuppressed(rollbackException);
            }
            throw exception;
        } finally {
            connection.setAutoCommit(autoCommit);
        }
    }

    private void bindDetails(PreparedStatement statement, CampaignDetails details) throws SQLException {
        statement.setString(1, details.name());
        statement.setString(2, details.description());
        statement.setObject(3, details.startDate());
        statement.setObject(4, details.endDate());
        statement.setBigDecimal(5, details.fundraisingTarget());
        statement.setInt(6, details.categoryId());
    }

    private Connection connection() throws SQLException {
        return DatabaseConnection.getInstance().getConnection();
    }
}
