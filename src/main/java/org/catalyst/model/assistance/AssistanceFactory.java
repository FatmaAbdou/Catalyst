package org.catalyst.model.assistance;

import java.util.Locale;

public final class AssistanceFactory {

    public AssistanceRecord createAssistance(String type) {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException(
                    "Choose an assistance type."
            );
        }

        return switch (type.trim().toUpperCase(Locale.ROOT)) {
            case "MONETARY" -> new MonetaryAssistance();
            case "IN_KIND" -> new InKindAssistance();
            default -> throw new IllegalArgumentException(
                    "Unsupported assistance type: " + type
            );
        };
    }

    public AssistanceRecord restoreAssistance(String type, AssistanceStatus status) {
        if (status == null) {
            throw new IllegalArgumentException(
                    "A saved assistance status is required."
            );
        }

        AssistanceRecord record = createAssistance(type);
        AssistanceState restoredState = switch (status) {
            case PENDING -> new PendingState();
            case APPROVED -> new ApprovedState();
            case DISTRIBUTED -> new DistributedState();
            case EVALUATED -> new EvaluatedState();
            case REJECTED -> new RejectedState();
        };
        record.transitionTo(restoredState);
        return record;
    }
}
