// CardPayment.java
package org.catalyst.model.payment;

import java.math.BigDecimal;

/** External card service (the Adaptee). Simulated. */
public final class CardPayment {
    public boolean processCard(BigDecimal amount) {
        System.out.println("[DEMO CARD] Charged " + amount);
        return true;
    }
}