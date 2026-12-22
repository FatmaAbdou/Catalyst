// QRCode.java
package org.catalyst.model.receipt;

public final class QRCode extends ReceiptDecorator {
    private final String verificationUrl;

    public QRCode(Receipt receipt, String verificationUrl) {
        super(receipt);
        this.verificationUrl = verificationUrl;
    }

    @Override
    public String PrintReceipt() {
        return super.PrintReceipt() + "\n\nVerify (QR): " + verificationUrl;
    }
}