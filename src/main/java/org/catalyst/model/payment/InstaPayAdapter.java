// InstaPayAdapter.java (new)
package org.catalyst.model.payment;

import java.math.BigDecimal;

public final class InstaPayAdapter implements PaymentStrategy {
    private final InstaPayPayment instaPay;

    public InstaPayAdapter(InstaPayPayment instaPay) {
        this.instaPay = instaPay;
    }
    @Override
    public PaymentMethod getMethod() {
        return PaymentMethod.INSTAPAY;
    }

    @Override
    public void validate(String detail) {
        if (detail == null || !detail.contains("@")) {
            throw new IllegalArgumentException("Enter a valid handle.");
        }
    }

    @Override
    public PaymentResult pay(BigDecimal amount, String detail) {
        validate(detail);
        return instaPay.processPayment(amount)
                ? PaymentResult.confirmed("INSTAPAY")
                : new PaymentResult(PaymentStatus.FAILED, null);
    }
}