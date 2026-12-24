package org.catalyst.repo;

import org.catalyst.model.donation.DonationTemplate;
import org.catalyst.model.donation.InKindDonation;
import org.catalyst.model.donation.MonetaryDonation;
import org.catalyst.model.user.Donor;
import org.catalyst.service.DonorLookup;
import org.catalyst.model.donation.DonationRecord;
import org.catalyst.model.donation.DonationType;
import org.catalyst.model.communication.DeliveryResult;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Optional;

/** Database operations for donations and their payments. */
public final class DonationRepository implements DonorLookup {

    /** Finds an active donor account by email so an officer can record a donation for them. */
    @Override
    public Optional<Donor> findById(String email) throws SQLException {
        String sql = """
                SELECT u.user_id, u.name, u.email, u.contact_info, d.organization
                FROM users u
                JOIN donors d ON d.user_id = u.user_id
                WHERE LOWER(u.email) = ? AND u.status = 'ACTIVE'
                """;
        Connection connection = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email.trim().toLowerCase(Locale.ROOT));
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                String organization = result.getString("organization");
                Donor donor = new Donor(
                        result.getString("name"),
                        result.getString("email"),
                        result.getString("contact_info"),
                        organization == null ? "" : organization);
                donor.setId(result.getInt("user_id"));
                return Optional.of(donor);
            }
        }
    }

    /**
     * Saves a processed donation. The donation row, its type-specific row and (for money) the
     * payment transaction are written in one transaction, so either all of them exist or none do.
     */
    public void save(DonationTemplate donation) throws SQLException {
        Connection connection = DatabaseConnection.getInstance().getConnection();
        boolean originalAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            int donationId = insertDonation(connection, donation);
            if (donation instanceof MonetaryDonation monetary) {
                insertMonetaryDonation(connection, donationId, monetary);
                insertPaymentTransaction(connection, donationId, monetary);
            } else if (donation instanceof InKindDonation inKind) {
                insertInKindDonation(connection, donationId, inKind);
            } else {
                throw new IllegalArgumentException("Unsupported donation type.");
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
            connection.setAutoCommit(originalAutoCommit);
        }
    }

    /** donations.donor_id points at the donors table, so it is looked up from the user's id. */
    private int insertDonation(Connection connection, DonationTemplate donation) throws SQLException {
        String sql = """
                INSERT INTO donations (donor_id, donation_reference, donation_type, donation_date)
                SELECT donor_id, ?, ?, ? FROM donors WHERE user_id = ?
                RETURNING donation_id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, donation.getReference());
            statement.setString(2, donation.getType().name());
            statement.setObject(3, donation.getDate());
            statement.setInt(4, donation.getDonor().getId());
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("This account has no donor profile.");
                }
                return result.getInt(1);
            }
        }
    }

    private void insertMonetaryDonation(
            Connection connection, int donationId, MonetaryDonation donation) throws SQLException {
        String sql = """
                INSERT INTO monetary_donations (donation_id, amount, payment_method)
                VALUES (?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, donationId);
            statement.setBigDecimal(2, donation.getValue());
            statement.setString(3, donation.getPaymentMethod().getDonationCategory());
            statement.executeUpdate();
        }
    }

    private void insertPaymentTransaction(
            Connection connection, int donationId, MonetaryDonation donation) throws SQLException {
        String sql = """
                INSERT INTO payment_transactions
                    (donation_id, provider_reference, payment_method, amount, status)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, donationId);
            statement.setString(2, donation.getPaymentResult().providerReference());
            statement.setString(3, donation.getPaymentMethod().name());
            statement.setBigDecimal(4, donation.getValue());
            statement.setString(5, donation.getPaymentResult().status().name());
            statement.executeUpdate();
        }
    }

        /** The table needs a quantity and unit, so we store the number of items. */
    private void insertInKindDonation(
            Connection connection, int donationId, InKindDonation donation) throws SQLException {
        String sql = """
                INSERT INTO in_kind_donations (donation_id, item_description, quantity, unit)
                VALUES (?, ?, ?, 'items')
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, donationId);
            statement.setString(2, String.join(", ", donation.getItems()));
            statement.setInt(3, donation.getItems().size());
            statement.executeUpdate();
        }
    }

    public void saveReceipt(String reference, String receipt) throws SQLException {
        Connection connection = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE donations SET receipt_text = ? WHERE donation_reference = ?")) {
            statement.setString(1, receipt);
            statement.setString(2, reference);
            statement.executeUpdate();
        }
    }

    /** Every donation, newest first. For donation officers. */
    public List<DonationRecord> findAll() throws SQLException {
        return find(null);
    }

    /** Only the donations made by this user. For donors. */
    public List<DonationRecord> findByDonor(int userId) throws SQLException {
        return find(userId);
    }

    private List<DonationRecord> find(Integer userId) throws SQLException {
        String sql = """
                SELECT n.donation_reference, n.donation_date, n.donation_type, n.receipt_text,
                    d.donor_id, d.donor_name, d.organization, u.email,
                    COALESCE(u.contact_info, d.contact_info) AS contact,
                    m.amount, COALESCE(p.payment_method, m.payment_method) AS method,
                    k.item_description
                FROM donations n
                JOIN donors d ON d.donor_id = n.donor_id
                LEFT JOIN users u ON u.user_id = d.user_id
                LEFT JOIN monetary_donations m ON m.donation_id = n.donation_id
                LEFT JOIN payment_transactions p ON p.donation_id = n.donation_id
                LEFT JOIN in_kind_donations k ON k.donation_id = n.donation_id
                """
                + (userId == null ? "" : "WHERE d.user_id = ?\n")
                + "ORDER BY n.donation_date DESC, n.donation_id DESC";
        Connection connection = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (userId != null) {
                statement.setInt(1, userId);
            }
            try (ResultSet result = statement.executeQuery()) {
                List<DonationRecord> records = new ArrayList<>();
                while (result.next()) {
                    records.add(new DonationRecord(
                            result.getString("donation_reference"),
                            result.getObject("donation_date", LocalDate.class),
                            DonationType.valueOf(result.getString("donation_type")),
                            result.getInt("donor_id"), result.getString("donor_name"),
                            result.getString("email"), result.getString("contact"),
                            result.getString("organization"), result.getBigDecimal("amount"),
                            result.getString("method"), result.getString("item_description"),
                            result.getString("receipt_text")));
                }
                return records;
            }
        }
    }

    public void saveNotification(int userId, String subject, String body, DeliveryResult result) throws SQLException {
        String sql = """
                INSERT INTO communications
                    (recipient_user_id, channel, subject, message_content, sending_status, error_message)
                VALUES (?, 'EMAIL', ?, ?, ?, ?)
                """;
        Connection connection = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            statement.setString(2, subject);
            statement.setString(3, body);
            statement.setString(4, result.getStatus());
            statement.setString(5, result.getErrorMessage());
            statement.executeUpdate();
        }
    }
}
