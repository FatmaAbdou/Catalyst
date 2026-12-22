// CheckPayment.java
package org.catalyst.model.payment;

import java.math.BigDecimal;

public final class CheckPayment implements PaymentStrategy {
    @Override
public PaymentResult pay(BigDecimal amount, String detail) {
    String number = detail == null ? "" : detail.trim();
    if (!number.matches("[A-Za-z0-9-]{1,40}")) {
        throw new IllegalArgumentException(
                "Enter the check number (letters, digits and dashes, up to 40 characters).");
    }
    return new PaymentResult(PaymentStatus.CONFIRMED, "CHECK-" + number);
}

    @Override
    public PaymentMethod getMethod() {
        return PaymentMethod.CHECK;
    }
}