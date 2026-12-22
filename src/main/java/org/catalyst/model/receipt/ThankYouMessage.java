package org.catalyst.model.receipt;

public final class ThankYouMessage extends ReceiptDecorator {
    private final String text;

    public ThankYouMessage(Receipt receipt, String text) {
        super(receipt);
        this.text = text;
    }

    @Override
    public String PrintReceipt() {
        return super.PrintReceipt() + "\n\n" + text;
    }
}