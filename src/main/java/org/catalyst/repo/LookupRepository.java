package org.catalyst.repo;

import org.catalyst.model.admin.LookupCatalog;
import org.catalyst.model.admin.LookupEntry;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Catalog writes use stable IDs so editing a name preserves existing references. */
public final class LookupRepository {
    public List<LookupEntry> list(LookupCatalog catalog) throws SQLException {
        Table table = Table.of(catalog);
        String description = table.hasDescription() ? "description" : "NULL";
        String sql = """
                SELECT %s, %s, %s, active FROM %s ORDER BY lower(%s), %s
                """.formatted(table.id(), table.name(), description, table.tableName(), table.name(), table.id());
        List<LookupEntry> items = new ArrayList<>();
        try (var statement = prepare(sql); var result = statement.executeQuery()) {
            while (result.next()) {
                items.add(new LookupEntry(result.getInt(1), result.getString(2),
                        result.getString(3), result.getBoolean(4)));
            }
        }
        return items;
    }

    public void create(LookupCatalog catalog, String name, String description) throws SQLException {
        Table table = Table.of(catalog);
        String columns = table.hasDescription() ? table.name() + ", description" : table.name();
        String values = table.hasDescription() ? "?, ?" : "?";
        try (var statement = prepare("INSERT INTO %s (%s) VALUES (%s)".formatted(table.tableName(), columns, values))) {
            statement.setString(1, name);
            if (table.hasDescription()) {
                statement.setString(2, description);
            }
            executeChange(statement);
        }
    }

    public void update(LookupCatalog catalog, int id, String name, String description) throws SQLException {
        Table table = Table.of(catalog);
        String fields = table.name() + (table.hasDescription() ? " = ?, description = ?" : " = ?");
        try (var statement = prepare("UPDATE %s SET %s WHERE %s = ?".formatted(table.tableName(), fields, table.id()))) {
            statement.setString(1, name);
            int idPosition = 2;
            if (table.hasDescription()) {
                statement.setString(2, description);
                idPosition++;
            }
            statement.setInt(idPosition, id);
            executeChange(statement);
        }
    }

    public void setActive(LookupCatalog catalog, int id, boolean active) throws SQLException {
        Table table = Table.of(catalog);
        try (var statement = prepare("UPDATE %s SET active = ? WHERE %s = ?".formatted(table.tableName(), table.id()))) {
            statement.setBoolean(1, active);
            statement.setInt(2, id);
            executeChange(statement);
        }
    }

    public void delete(LookupCatalog catalog, int id) throws SQLException {
        Table table = Table.of(catalog);
        try (var statement = prepare("DELETE FROM %s WHERE %s = ?".formatted(table.tableName(), table.id()))) {
            statement.setInt(1, id);
            executeChange(statement);
        }
    }

    private PreparedStatement prepare(String sql) throws SQLException {
        return DatabaseConnection.getInstance().getConnection().prepareStatement(sql);
    }

    private void executeChange(PreparedStatement statement) throws SQLException {
        try {
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("This entry no longer exists. Refresh the list.");
            }
        } catch (SQLException exception) {
            if ("23505".equals(exception.getSQLState())) {
                throw new IllegalArgumentException("An entry with this name already exists.", exception);
            }
            if ("23503".equals(exception.getSQLState())) {
                throw new IllegalArgumentException("This entry is in use. Retire it to preserve its history.", exception);
            }
            throw exception;
        }
    }

    private record Table(String tableName, String id, String name, boolean hasDescription) {
        static Table of(LookupCatalog catalog) {
            return switch (catalog) {
                case ASSISTANCE_CATEGORIES -> new Table("assistance_categories", "category_id", "category_name", true);
                case VOLUNTEER_SKILLS -> new Table("skills", "skill_id", "skill_name", false);
            };
        }
    }
}
