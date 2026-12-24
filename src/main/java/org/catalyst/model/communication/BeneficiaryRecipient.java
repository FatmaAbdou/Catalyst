package org.catalyst.model.communication;

/** Contact adapter for a beneficiary who does not have a Catalyst user account. */
public final class BeneficiaryRecipient implements Recipient {
    private final int beneficiaryId;
    private final String name;
    private final String email;

    public BeneficiaryRecipient(int beneficiaryId, String name, String email) {
        if (beneficiaryId <= 0 || name == null || name.isBlank()
                || email == null || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("A saved beneficiary with a valid email address is required.");
        }
        this.beneficiaryId = beneficiaryId;
        this.name = name;
        this.email = email.trim();
    }

    @Override public int getId() { return 0; }
    @Override public int getBeneficiaryId() { return beneficiaryId; }
    @Override public String getName() { return name; }
    @Override public String getEmail() { return email; }
    @Override public String getPhone() { return null; }
    @Override public String getSocialHandle() { return null; }
    @Override public String getPreferredChannel() { return "email"; }
    @Override public boolean isOptedIn() { return true; }
}
