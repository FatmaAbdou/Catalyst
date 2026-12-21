package org.catalyst.model.assistance;

import org.catalyst.model.beneficiary.Beneficiary;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public abstract class AssistanceRecord {

    private int recordID;
    private Integer eventID;
    private String eventName;
    private LocalDate date;
    private String category;
    private String notes = "";
    private final List<ImpactEvaluation> evaluations = new ArrayList<>();

    private AssistanceState state = new PendingState();

    // Allows the factory to create a draft that is completed afterward.
    protected AssistanceRecord() {
    }

    public int getRecordID() {
        return recordID;
    }

    public void setRecordID(int recordID) {
        if (recordID <= 0) {
            throw new IllegalArgumentException(
                    "Record ID must be positive."
            );
        }

        if (this.recordID != 0 && this.recordID != recordID) {
            throw new IllegalStateException(
                    "An assigned record ID cannot be changed."
            );
        }

        this.recordID = recordID;
    }

    public Integer getEventID() {
        return eventID;
    }

    public void setEventID(Integer eventID) {
        if (eventID != null && eventID <= 0) {
            throw new IllegalArgumentException("Event ID must be positive.");
        }

        this.eventID = eventID;
    }

    public String getEventName() {
        return eventName;
    }

    public void setEventName(String eventName) {
        this.eventName = eventName == null || eventName.isBlank()
                ? null
                : eventName.trim();
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        if (date == null || date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Delivery date must be today or earlier."
            );
        }

        this.date = date;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException(
                    "An assistance category is required."
            );
        }

        this.category = category.trim();
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes == null ? "" : notes.trim();
    }

    public final AssistanceStatus getStatus() {
        return state.getStatus();
    }

    public final void approve() {
        state.approve(this);
    }

    public final void reject() {
        state.reject(this);
    }

    public final void distribute(
            Beneficiary beneficiary,
            LocalDate deliveryDate,
            DistributionRecorder recorder) throws SQLException {
        state.distribute(this, beneficiary, deliveryDate, recorder);
    }

    public final void evaluate(ImpactEvaluation evaluation) {
        if (evaluation == null) {
            throw new IllegalArgumentException("Provide an impact evaluation.");
        }
        state.evaluate(this, evaluation);
    }

    public List<ImpactEvaluation> getEvaluations() {
        return List.copyOf(evaluations);
    }

    void appendEvaluation(ImpactEvaluation evaluation) {
        if (date == null || evaluation.evaluationDate().isBefore(date)) {
            throw new IllegalArgumentException(
                    "The evaluation date must be on or after delivery."
            );
        }
        evaluations.add(evaluation);
    }

    final void transitionTo(AssistanceState nextState) {
        state = nextState;
    }

    public abstract String getSummary();

    @FunctionalInterface
    public interface DistributionRecorder {
        void save(String confirmation) throws SQLException;
    }

    final void executeDistribution(
            Beneficiary beneficiary,
            LocalDate deliveryDate,
            DistributionRecorder recorder) throws SQLException {

        validateBeneficiary(beneficiary, deliveryDate);
        validateDetails();
        String confirmation = performDistribution();
        recordDistribution(deliveryDate, confirmation, recorder);
    }

    private void validateBeneficiary(Beneficiary beneficiary, LocalDate deliveryDate) {
        if (recordID <= 0 || beneficiary == null || beneficiary.getBeneficiaryID() <= 0) {
            throw new IllegalArgumentException("Choose a saved assistance record and beneficiary.");
        }

        if (deliveryDate == null || deliveryDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Delivery date must be today or earlier.");
        }
    }

    protected abstract String performDistribution();

    private void recordDistribution(
            LocalDate deliveryDate, String confirmation, DistributionRecorder recorder)
            throws SQLException {
        recorder.save(confirmation);
        this.date = deliveryDate;
    }

    protected abstract void validateDetails();
}
