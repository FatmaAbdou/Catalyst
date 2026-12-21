package org.catalyst.service;

import org.catalyst.model.admin.LookupCatalog;
import org.catalyst.model.admin.LookupEntry;
import org.catalyst.model.user.AccountDetails;
import org.catalyst.model.user.AccountSummary;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserFactory;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.AdminAccountRepository;
import org.catalyst.repo.LookupRepository;

import java.sql.SQLException;
import java.util.List;

final class AdminService implements AdminOperations {
    private final AdminAccountRepository accounts;
    private final PasswordHasher hasher;
    private final LookupRepository lookups = new LookupRepository();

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

    @Override
    public List<LookupEntry> listLookupEntries(LookupCatalog catalog) throws SQLException {
        return lookups.list(catalog);
    }

    @Override
    public void createLookupEntry(LookupCatalog catalog, String name, String description) throws SQLException {
        lookups.create(catalog, lookupName(name), cleanDescription(description));
    }

    @Override
    public void updateLookupEntry(LookupCatalog catalog, int id, String name, String description)
            throws SQLException {
        lookups.update(catalog, id, lookupName(name), cleanDescription(description));
    }

    @Override
    public void setLookupEntryActive(LookupCatalog catalog, int id, boolean active) throws SQLException {
        lookups.setActive(catalog, id, active);
    }

    @Override
    public void deleteLookupEntry(LookupCatalog catalog, int id) throws SQLException {
        lookups.delete(catalog, id);
    }

    private String lookupName(String name) {
        String cleaned = name == null ? "" : name.strip();
        if (cleaned.isBlank() || cleaned.length() > 120) {
            throw new IllegalArgumentException("Enter a name between 1 and 120 characters.");
        }
        return cleaned;
    }

    private String cleanDescription(String description) {
        return description == null || description.isBlank() ? null : description.strip();
    }
}
