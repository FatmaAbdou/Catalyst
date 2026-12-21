
package org.catalyst.repo;

import io.github.cdimascio.dotenv.Dotenv;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Provides the legacy shared connection and dedicated connections for transactions. */
public final class DatabaseConnection {

    private static final DatabaseConnection INSTANCE = new DatabaseConnection();

    // Load .env from the project root
    private static final Dotenv dotenv = Dotenv.configure()
            .directory(System.getProperty("user.dir"))
            .ignoreIfMissing()
            .load();

    private Connection connection;

    private DatabaseConnection() {
    }

    public static DatabaseConnection getInstance() {
        return INSTANCE;
    }

    /** Returns the shared connection, opening it the first time it is needed. */
    public synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connection = openConnection();
        }

        return connection;
    }

    /** Closes the shared connection when the application exits. */
    public synchronized void close() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
        connection = null;
    }

    /** Opens a dedicated connection. The caller must close it. */
    public Connection openConnection() throws SQLException {
        String url = "jdbc:postgresql://" + requiredEnv("DB_HOST") + ":"
                + requiredEnv("DB_PORT") + "/" + requiredEnv("DB_NAME") + "?sslmode=require";
        return DriverManager.getConnection(url, requiredEnv("DB_USER"), requiredEnv("DB_PASSWORD"));
    }

    private String requiredEnv(String name) throws SQLException {
        String value = dotenv.get(name);

        if (value == null || value.isBlank()) {
            throw new SQLException(
                    "Missing required environment variable: " + name
            );
        }

        return value;
    }
}
