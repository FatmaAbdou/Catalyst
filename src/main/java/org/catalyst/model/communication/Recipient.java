package org.catalyst.model.communication;

/** Defines the contact details and notification preferences needed to receive messages. */
public interface Recipient {
    int getId();
    /** Non-zero only when this recipient is a beneficiary rather than a user account. */
    default int getBeneficiaryId() { return 0; }
    String getName();
    String getEmail();
    String getPhone();
    String getSocialHandle();
    String getPreferredChannel();
    boolean isOptedIn();
}

