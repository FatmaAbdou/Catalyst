package org.catalyst.service;

import org.catalyst.model.user.AccountDetails;
import org.catalyst.model.user.AdministratorFactory;
import org.catalyst.repo.AdminAccountRepository;
import org.catalyst.repo.DatabaseConnection;
import org.catalyst.repo.UserRepository;

import java.io.Console;
import java.sql.SQLException;
import java.util.Arrays;

/** Creates the first administrator from a terminal with access to the configured database. */
public final class BootstrapAdministrator {
    private BootstrapAdministrator() {
    }

    public static void main(String[] args) throws SQLException {
        Console console = System.console();
        if (console == null) {
            throw new IllegalStateException("Run administrator setup in an interactive terminal.");
        }
        AccountDetails details = new AccountDetails(console.readLine("Full name: "),
                console.readLine("Email: "), console.readLine("Contact information (optional): "));

        char[] password = console.readPassword("Password: ");
        char[] confirmation = console.readPassword("Confirm password: ");
        try {
            if (password == null || !Arrays.equals(password, confirmation)) {
                throw new IllegalArgumentException("The passwords do not match.");
            }
            var user = new AdministratorFactory().createUser(
                    details.name(), details.email(), details.contactInfo(), "");
            var accounts = new AdminAccountRepository(new UserRepository());
            accounts.bootstrap(user, AuthService.hashNewPassword(new PasswordHasher(), password));
            console.printf("Administrator account created.%n");
        } finally {
            if (password != null) {
                Arrays.fill(password, '\0');
            }
            if (confirmation != null) {
                Arrays.fill(confirmation, '\0');
            }
            DatabaseConnection.getInstance().close();
        }
    }
}
