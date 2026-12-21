package org.catalyst.service;

import org.catalyst.model.admin.CampaignDetails;
import org.catalyst.model.admin.CampaignStatus;
import org.catalyst.model.admin.CampaignSummary;
import org.catalyst.model.admin.LookupCatalog;
import org.catalyst.model.admin.LookupEntry;
import org.catalyst.model.user.AccountDetails;
import org.catalyst.model.user.AccountSummary;
import org.catalyst.model.user.UserType;

import java.sql.SQLException;
import java.util.List;

/** Administrative use cases exposed to the JavaFX controllers. */
public interface AdminOperations {
    List<AccountSummary> listAccounts() throws SQLException;

    void createStaff(AccountDetails details, UserType role, char[] password) throws SQLException;

    void updateAccount(int id, AccountDetails details, UserType role, boolean active) throws SQLException;

    List<LookupEntry> listLookupEntries(LookupCatalog catalog) throws SQLException;

    void createLookupEntry(LookupCatalog catalog, String name, String description) throws SQLException;

    void updateLookupEntry(LookupCatalog catalog, int id, String name, String description) throws SQLException;

    void setLookupEntryActive(LookupCatalog catalog, int id, boolean active) throws SQLException;

    void deleteLookupEntry(LookupCatalog catalog, int id) throws SQLException;

    List<CampaignSummary> listCampaigns() throws SQLException;

    void createCampaign(CampaignDetails details) throws SQLException;

    void updateCampaign(int id, CampaignDetails details, CampaignStatus previous, CampaignStatus next)
            throws SQLException;

    void deleteDraftCampaign(int id) throws SQLException;
}
