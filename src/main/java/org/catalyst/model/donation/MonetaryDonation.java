// MonetaryDonation.java
package org.catalyst.model.donation;

import org.catalyst.model.payment.PaymentMethod;
import org.catalyst.model.payment.PaymentResult;
import org.catalyst.model.payment.PaymentStrategy;
import org.catalyst.model.user.Donor;

import java.math.BigDecimal;
import java.util.List;

public final class MonetaryDonation extends DonationTemplate {
    private final BigDecimal amount;
    private final PaymentMethod method;
    private final PaymentStrategy paymentStrategy;
    private PaymentResult paymentResult;
    private final String paymentDetail; 

    public MonetaryDonation(Donor donor, BigDecimal amount, PaymentMethod method, PaymentStrategy paymentStrategy, String paymentDetail) {
        super(donor);
        this.amount = amount;
        this.method = method;
        this.paymentStrategy = paymentStrategy;
        this.paymentDetail = paymentDetail;
    }

    @Override
    protected void validate() {
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2
                || amount.compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw new IllegalArgumentException("Enter a valid amount (positive, at most two decimals).");
        }
        if (paymentStrategy == null) {
            throw new IllegalArgumentException("Choose a payment method.");
        }
    }

    @Override
    protected void collectValue() {
        paymentResult = paymentStrategy.pay(amount, paymentDetail);
        if (!paymentResult.isConfirmed()) {
            throw new IllegalStateException("The payment was not confirmed, so no donation was recorded.");
        }
    }

    @Override
    public DonationType getType() {
        return DonationType.MONETARY;
    }

    @Override
    public BigDecimal getValue() {
        return amount;
    }

    @Override
    public List<String> describe() {
        return List.of(
                "Amount: " + CURRENCY + " " + amount.toPlainString(),
                "Payment method: " + method,
                "Payment reference: " + paymentResult.providerReference());
    }

    public PaymentMethod getPaymentMethod() {
        return method;
    }

    public PaymentResult getPaymentResult() {
        return paymentResult;
    }
}