// CardAdapter.java (new)
package org.catalyst.model.payment;

import java.math.BigDecimal;

public final class CardAdapter implements PaymentStrategy {
    private final CardPayment card;

    public CardAdapter(CardPayment card) {
        this.card = card;
    }

    @Override
    public PaymentMethod getMethod() {
        return PaymentMethod.CARD;
    }

    @Override
    public void validate(String detail) {
        String digits = detail == null ? "" : detail.replaceAll("[\\s-]", "");
        if (!digits.matches("\\d{12,19}")) {
            throw new IllegalArgumentException("Enter a valid card number.");
        }
    }

    @Override
    public PaymentResult pay(BigDecimal amount, String detail) {
        validate(detail);
        return card.processCard(amount)
                ? PaymentResult.confirmed("CARD")
                : new PaymentResult(PaymentStatus.FAILED, null);
    }
}