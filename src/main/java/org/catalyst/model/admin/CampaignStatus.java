package org.catalyst.model.admin;

public enum CampaignStatus {
    DRAFT("Draft"),
    ACTIVE("Active"),
    COMPLETED("Completed");

    private final String label;

    CampaignStatus(String label) {
        this.label = label;
    }

    public boolean canChangeTo(CampaignStatus next) {
        return this == next || this == DRAFT && next == ACTIVE || this == ACTIVE && next == COMPLETED;
    }

    @Override
    public String toString() {
        return label;
    }
}
