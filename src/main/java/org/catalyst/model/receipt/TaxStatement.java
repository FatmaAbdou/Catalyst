// TaxStatement.java
package org.catalyst.model.receipt;

import java.math.BigDecimal;

public final class TaxStatement extends ReceiptDecorator {
    private final String taxId;
    private final BigDecimal deductibleAmount;

    public TaxStatement(Receipt receipt, String taxId, BigDecimal deductibleAmount) {
        super(receipt);
        this.taxId = taxId;
        this.deductibleAmount = deductibleAmount;
    }

    @Override
    public String PrintReceipt() {
        return super.PrintReceipt() + "\n\nTax ID: " + taxId
                + "\nDeductible amount: EGP " + deductibleAmount.toPlainString();
    }
}