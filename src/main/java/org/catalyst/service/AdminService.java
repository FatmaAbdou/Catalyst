package org.catalyst.service;

import org.catalyst.model.user.AccountDetails;
import org.catalyst.model.user.AccountSummary;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserFactory;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.AdminAccountRepository;

import java.sql.SQLException;
import java.util.List;

final class AdminService implements AdminOperations {
    private final AdminAccountRepository accounts;
    private final PasswordHasher hasher;

    AdminService(AdminAccountRepository accounts, PasswordHasher hasher) {
        this.accounts = accounts;
        this.hasher = hasher;
    }

    @Override
    public List<AccountSummary> listAccounts() throws SQLException {
        return accounts.list();
    }

    @Override
    public void createStaff(AccountDetails details, UserType role, char[] password) throws SQLException {
        if (role == null || !role.isStaff()) {
            throw new IllegalArgumentException("Choose a staff role.");
        }
        User user = UserFactory.forType(role).createUser(details.name(), details.email(), details.contactInfo(), "");
        accounts.createStaff(user, AuthService.hashNewPassword(hasher, password));
    }

    @Override
    public void updateAccount(int id, AccountDetails details, UserType role, boolean active) throws SQLException {
        accounts.update(id, details, role, active);
    }
}
