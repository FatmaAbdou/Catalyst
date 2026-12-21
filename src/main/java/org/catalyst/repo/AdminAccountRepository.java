package org.catalyst.repo;

import org.catalyst.model.user.AccountDetails;
import org.catalyst.model.user.AccountSummary;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class AdminAccountRepository {
    private final UserRepository users;

    public AdminAccountRepository(UserRepository users) {
        this.users = users;
    }

    public boolean isActiveAdministrator(int userId) throws SQLException {
        String sql = """
                SELECT 1 FROM users u
                JOIN user_roles ur ON ur.user_id = u.user_id
                JOIN roles r ON r.role_id = ur.role_id
                WHERE u.user_id = ? AND u.status = 'ACTIVE' AND r.role_name = 'ADMINISTRATOR'
                """;
        try (var statement = connection().prepareStatement(sql)) {
            statement.setInt(1, userId);
            try (var result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    public List<AccountSummary> list() throws SQLException {
        String sql = """
                SELECT u.user_id, u.name, u.email, u.contact_info, u.status, r.role_name
                FROM users u
                LEFT JOIN user_roles ur ON ur.user_id = u.user_id
                LEFT JOIN roles r ON r.role_id = ur.role_id
                ORDER BY lower(u.name), u.user_id
                """;
        List<AccountSummary> accounts = new ArrayList<>();
        try (var statement = connection().prepareStatement(sql); var result = statement.executeQuery()) {
            while (result.next()) {
                String roleName = result.getString("role_name");
                accounts.add(new AccountSummary(result.getInt("user_id"), result.getString("name"),
                        result.getString("email"), result.getString("contact_info"),
                        roleName == null ? null : UserType.valueOf(roleName),
                        "ACTIVE".equals(result.getString("status"))));
            }
        }
        return accounts;
    }

    public void createStaff(User user, String passwordHash) throws SQLException {
        if (!user.getUserType().isStaff()) {
            throw new IllegalArgumentException("Choose a staff role.");
        }
        write(connection -> users.insertAccount(connection, user, passwordHash));
    }

    /** Called by the local provisioning command for a database with no administrator. */
    public void bootstrap(User user, String passwordHash) throws SQLException {
        if (user.getUserType() != UserType.ADMINISTRATOR) {
            throw new IllegalArgumentException("Choose the administrator role.");
        }
        write(connection -> {
            try (var statement = connection.prepareStatement("""
                    SELECT 1 FROM user_roles ur JOIN roles r ON r.role_id = ur.role_id
                    WHERE r.role_name = 'ADMINISTRATOR'
                    """); var result = statement.executeQuery()) {
                if (result.next()) {
                    throw new IllegalArgumentException("An administrator account already exists.");
                }
            }
            users.insertAccount(connection, user, passwordHash);
        });
    }

    public void update(int id, AccountDetails details, UserType role, boolean active) throws SQLException {
        write(connection -> {
            UserType previousRole = findRole(connection, id);
            if (role != previousRole && (previousRole == null || !previousRole.isStaff()
                    || role == null || !role.isStaff())) {
                throw new IllegalArgumentException("Role changes are available between staff roles.");
            }
            if (isActiveAdministrator(id) && (!active || role != UserType.ADMINISTRATOR)
                    && !hasOtherActiveAdministrator(connection, id)) {
                throw new IllegalArgumentException("At least one administrator must remain active.");
            }

            try (var statement = connection.prepareStatement("""
                    UPDATE users SET name = ?, email = ?, contact_info = ?, status = ? WHERE user_id = ?
                    """)) {
                statement.setString(1, details.name());
                statement.setString(2, details.email());
                statement.setString(3, details.contactInfo());
                statement.setString(4, active ? "ACTIVE" : "INACTIVE");
                statement.setInt(5, id);
                if (statement.executeUpdate() != 1) {
                    throw new IllegalArgumentException("The account no longer exists.");
                }
            }
            if (previousRole == UserType.DONOR) {
                try (var statement = connection.prepareStatement("""
                        UPDATE donors SET donor_name = ?, contact_info = ? WHERE user_id = ?
                        """)) {
                    statement.setString(1, details.name());
                    statement.setString(2, details.contactInfo());
                    statement.setInt(3, id);
                    statement.executeUpdate();
                }
            }
            if (role != previousRole) {
                try (var statement = connection.prepareStatement("""
                        UPDATE user_roles SET role_id = (SELECT role_id FROM roles WHERE role_name = ?)
                        WHERE user_id = ?
                        """)) {
                    statement.setString(1, role.name());
                    statement.setInt(2, id);
                    statement.executeUpdate();
                }
            }
        });
    }

    private UserType findRole(Connection connection, int id) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT r.role_name FROM user_roles ur JOIN roles r ON r.role_id = ur.role_id
                WHERE ur.user_id = ?
                """)) {
            statement.setInt(1, id);
            try (var result = statement.executeQuery()) {
                return result.next() ? UserType.valueOf(result.getString(1)) : null;
            }
        }
    }

    private boolean hasOtherActiveAdministrator(Connection connection, int id) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1 FROM users u
                JOIN user_roles ur ON ur.user_id = u.user_id
                JOIN roles r ON r.role_id = ur.role_id
                WHERE u.user_id <> ? AND u.status = 'ACTIVE' AND r.role_name = 'ADMINISTRATOR'
                """)) {
            statement.setInt(1, id);
            try (var result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private void write(AccountWrite operation) throws SQLException {
        Connection connection = connection();
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            // Serialize staff provisioning and role/status changes across application instances.
            try (var statement = connection.prepareStatement("""
                    SELECT 1 FROM roles WHERE role_name = 'ADMINISTRATOR' FOR NO KEY UPDATE
                    """); var result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("The administrator role is missing. Apply the database migrations.");
                }
            }
            operation.run(connection);
            connection.commit();
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.rollback();
            } catch (SQLException rollbackException) {
                exception.addSuppressed(rollbackException);
            }
            if (exception instanceof SQLException sqlException && "23505".equals(sqlException.getSQLState())) {
                throw new IllegalArgumentException("An account with this email already exists.", exception);
            }
            throw exception;
        } finally {
            connection.setAutoCommit(autoCommit);
        }
    }

    private Connection connection() throws SQLException {
        return DatabaseConnection.getInstance().getConnection();
    }

    @FunctionalInterface
    private interface AccountWrite {
        void run(Connection connection) throws SQLException;
    }
}
