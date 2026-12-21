package org.catalyst.service;

import org.catalyst.model.user.AccountDetails;
import org.catalyst.model.user.AccountSummary;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.AdminAccountRepository;
import org.catalyst.repo.UserRepository;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/** Checks the current session and persisted permissions before forwarding administrative calls. */
public final class AdminProtectionProxy implements AdminOperations {
    private final Supplier<User> currentUser;
    private final AdminAccountRepository accounts;
    private final AdminOperations delegate;

    public AdminProtectionProxy(Supplier<User> currentUser, UserRepository users, PasswordHasher hasher) {
        this.currentUser = currentUser;
        this.accounts = new AdminAccountRepository(users);
        this.delegate = new AdminService(accounts, hasher);
    }

    @Override
    public List<AccountSummary> listAccounts() throws SQLException {
        requireAdministrator();
        return delegate.listAccounts();
    }

    @Override
    public void createStaff(AccountDetails details, UserType role, char[] password) throws SQLException {
        try {
            requireAdministrator();
            delegate.createStaff(details, role, password);
        } finally {
            if (password != null) {
                Arrays.fill(password, '\0');
            }
        }
    }

    @Override
    public void updateAccount(int id, AccountDetails details, UserType role, boolean active) throws SQLException {
        requireAdministrator();
        delegate.updateAccount(id, details, role, active);
    }

    private void requireAdministrator() throws SQLException {
        User user = currentUser.get();
        if (user == null || user.getId() <= 0 || user.getUserType() != UserType.ADMINISTRATOR
                || !accounts.isActiveAdministrator(user.getId())) {
            throw new SecurityException("Sign in with an active administrator account.");
        }
    }
}
