package org.catalyst.model.payment;

import java.math.BigDecimal;

/** One way of collecting money for a donation (the Strategy in the payment design). */
public interface PaymentStrategy {
    /** Throws IllegalArgumentException if the detail is not acceptable. */
    default void validate(String detail) {
    }

    PaymentMethod getMethod();

    PaymentResult pay(BigDecimal amount, String detail);
}
