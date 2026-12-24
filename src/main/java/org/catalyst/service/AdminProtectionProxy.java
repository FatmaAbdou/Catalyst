package org.catalyst.service;

import org.catalyst.model.Event.EventCampaign;
import org.catalyst.model.Event.EventDetails;
import org.catalyst.model.Event.EventStatus;
import org.catalyst.model.Event.ManagedEvent;
import org.catalyst.model.admin.CampaignDetails;
import org.catalyst.model.admin.CampaignStatus;
import org.catalyst.model.admin.CampaignSummary;
import org.catalyst.model.admin.LookupCatalog;
import org.catalyst.model.admin.LookupEntry;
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

    @Override
    public List<LookupEntry> listLookupEntries(LookupCatalog catalog) throws SQLException {
        requireAdministrator();
        return delegate.listLookupEntries(catalog);
    }

    @Override
    public void createLookupEntry(LookupCatalog catalog, String name, String description) throws SQLException {
        requireAdministrator();
        delegate.createLookupEntry(catalog, name, description);
    }

    @Override
    public void updateLookupEntry(LookupCatalog catalog, int id, String name, String description) throws SQLException {
        requireAdministrator();
        delegate.updateLookupEntry(catalog, id, name, description);
    }

    @Override
    public void setLookupEntryActive(LookupCatalog catalog, int id, boolean active) throws SQLException {
        requireAdministrator();
        delegate.setLookupEntryActive(catalog, id, active);
    }

    @Override
    public void deleteLookupEntry(LookupCatalog catalog, int id) throws SQLException {
        requireAdministrator();
        delegate.deleteLookupEntry(catalog, id);
    }

    @Override
    public List<CampaignSummary> listCampaigns() throws SQLException {
        requireAdministrator();
        return delegate.listCampaigns();
    }

    @Override
    public void createCampaign(CampaignDetails details) throws SQLException {
        requireAdministrator();
        delegate.createCampaign(details);
    }

    @Override
    public void updateCampaign(int id, CampaignDetails details, CampaignStatus previous, CampaignStatus next)
            throws SQLException {
        requireAdministrator();
        delegate.updateCampaign(id, details, previous, next);
    }

    @Override
    public void deleteDraftCampaign(int id) throws SQLException {
        requireAdministrator();
        delegate.deleteDraftCampaign(id);
    }

    @Override
    public List<ManagedEvent> listEvents() throws SQLException {
        requireAdministrator();
        return delegate.listEvents();
    }

    @Override
    public List<EventCampaign> listEventCampaigns() throws SQLException {
        requireAdministrator();
        return delegate.listEventCampaigns();
    }

    @Override
    public int createEvent(EventDetails details, String type, Integer campaignId) throws SQLException {
        requireAdministrator();
        return delegate.createEvent(details, type, campaignId);
    }

    @Override
    public void updateEvent(int id, EventDetails details, Integer campaignId) throws SQLException {
        requireAdministrator();
        delegate.updateEvent(id, details, campaignId);
    }

    @Override
    public void setEventStatus(int id, EventStatus status) throws SQLException {
        requireAdministrator();
        delegate.setEventStatus(id, status);
    }

    private void requireAdministrator() throws SQLException {
        User user = currentUser.get();
        if (user == null || user.getId() <= 0 || user.getUserType() != UserType.ADMINISTRATOR
                || !accounts.isActiveAdministrator(user.getId())) {
            throw new SecurityException("Sign in with an active administrator account.");
        }
    }
}
