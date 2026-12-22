// Branding.java
package org.catalyst.model.receipt;

public final class Branding extends ReceiptDecorator {
    private final String logo;
    private final String organizationName;

    public Branding(Receipt receipt, String logo, String organizationName) {
        super(receipt);
        this.logo = logo;
        this.organizationName = organizationName;
    }

    @Override
    public String PrintReceipt() {
        return logo + " " + organizationName + " - Donation receipt\n\n" + super.PrintReceipt();
    }
}