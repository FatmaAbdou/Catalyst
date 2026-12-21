package org.catalyst.model.assistance;

import java.time.LocalDate;

public record ImpactEvaluation(
        int evaluationID,
        LocalDate evaluationDate,
        int impactScore,
        String outcome,
        String feedback,
        boolean followUpRequired) {

    public ImpactEvaluation {
        if (evaluationID < 0) {
            throw new IllegalArgumentException("Evaluation ID cannot be negative.");
        }

        if (evaluationDate == null || evaluationDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Evaluation date must be today or earlier.");
        }

        if (impactScore < 1 || impactScore > 5) {
            throw new IllegalArgumentException("Impact score must be between 1 and 5.");
        }

        outcome = outcome == null ? "" : outcome.trim();
        feedback = feedback == null ? "" : feedback.trim();

        if (outcome.isBlank()) {
            throw new IllegalArgumentException("Describe the outcome.");
        }
    }

    public ImpactEvaluation(
            LocalDate evaluationDate,
            int impactScore,
            String outcome,
            String feedback,
            boolean followUpRequired) {
        this(0, evaluationDate, impactScore, outcome, feedback, followUpRequired);
    }
}