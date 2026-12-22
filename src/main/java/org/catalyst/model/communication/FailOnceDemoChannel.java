package org.catalyst.model.communication;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Demonstration-only channel for testing partial broadcast retries.
 * The first attempt succeeds for every other recipient and fails for the
 * recipients in alternating positions. A failed recipient succeeds on retry.
 */
public class FailOnceDemoChannel implements CommunicationStrategy {

    private final Map<Integer, Integer> attemptsByRecipient = new ConcurrentHashMap<>();
    private final AtomicInteger firstAttemptOrder = new AtomicInteger();

    @Override
    public DeliveryResult send(Message message) {
        if (message == null || message.getRecipients().size() != 1) {
            return new DeliveryResult(
                    "FAILED", getChannel(), null,
                    "The demo channel sends to one recipient per attempt."
            );
        }

        Recipient recipient = message.getRecipients().get(0);
        if (!recipient.isOptedIn()) {
            return new DeliveryResult(
                    "FAILED", getChannel(), recipient,
                    "Recipient has opted out."
            );
        }

        int attempt = attemptsByRecipient.merge(recipient.getId(), 1, Integer::sum);

        if (attempt == 1) {
            int position = firstAttemptOrder.incrementAndGet();

            // Alternate first-attempt outcomes: 1st succeeds, 2nd fails,
            // 3rd succeeds, 4th fails, and so on.
            if (position % 2 == 0) {
                System.out.println("[DEMO RETRY] First attempt FAILED for "
                        + recipient.getName());
                return new DeliveryResult(
                        "FAILED", getChannel(), recipient,
                        "Demo failure: this recipient is selected for retry."
                );
            }

            System.out.println("[DEMO RETRY] First attempt SUCCEEDED for "
                    + recipient.getName());
            printMessage(message);
            return new DeliveryResult("SIMULATED", getChannel(), recipient, null);
        }

        System.out.println("[DEMO RETRY] Retry SUCCEEDED for " + recipient.getName());
        printMessage(message);
        return new DeliveryResult("SIMULATED", getChannel(), recipient, null);
    }

    private void printMessage(Message message) {
        System.out.println("Subject: " + message.getSubject());
        System.out.println(message.getBody());
    }

    @Override
    public boolean supports(Recipient recipient) {
        return recipient != null;
    }

    @Override
    public boolean requiresRecipient() {
        return true;
    }

    @Override
    public String getChannel() {
        return "DEMO";
    }
}
