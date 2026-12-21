package org.catalyst;

import io.github.cdimascio.dotenv.Dotenv;
import org.flywaydb.core.Flyway;

/** Runs the versioned SQL migrations against the configured PostgreSQL database. */
public final class DatabaseMigrationRunner {
    private DatabaseMigrationRunner() {
    }

    public static void main(String[] args) {
        Dotenv config = Dotenv.configure().ignoreIfMissing().load();
        String host = requiredEnv(config, "DB_HOST");
        String port = requiredEnv(config, "DB_PORT");
        String database = requiredEnv(config, "DB_NAME");
        String username = requiredEnv(config, "DB_USER");
        String password = requiredEnv(config, "DB_PASSWORD");

        String jdbcUrl = "jdbc:postgresql://" + host + ":" + port + "/" + database + "?sslmode=require";

        Flyway flyway = Flyway.configure()
                .dataSource(jdbcUrl, username, password)
                .locations("classpath:db/migration")
                .load();

        var result = flyway.migrate();
        System.out.println("Flyway migration completed.");
        System.out.println("Migrations applied: " + result.migrationsExecuted);
    }

    private static String requiredEnv(Dotenv config, String name) {
        String value = config.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value;
    }
}
