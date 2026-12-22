// InstaPayPayment.java
package org.catalyst.model.payment;

import java.math.BigDecimal;

/** External InstaPay service (the Adaptee). Simulated. */
public final class InstaPayPayment {
    private final String instaPayHandle;

    public InstaPayPayment(String instaPayHandle) {
        this.instaPayHandle = instaPayHandle;
    }

    public boolean processPayment(BigDecimal amount) {
        System.out.println("[DEMO INSTAPAY] " + amount + " to " + instaPayHandle);
        return true;
    }
}