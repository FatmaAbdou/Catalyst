package org.catalyst.model.admin;

public enum LookupCatalog {
    ASSISTANCE_CATEGORIES("Assistance category"),
    VOLUNTEER_SKILLS("Volunteer skill");

    private final String entryLabel;

    LookupCatalog(String entryLabel) {
        this.entryLabel = entryLabel;
    }

    public String entryLabel() {
        return entryLabel;
    }
}
