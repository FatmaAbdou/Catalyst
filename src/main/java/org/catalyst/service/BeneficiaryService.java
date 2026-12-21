package org.catalyst.service;

import org.catalyst.model.assistance.AssistanceRecord;
import org.catalyst.model.assistance.AssistanceStatus;
import org.catalyst.model.assistance.ImpactEvaluation;
import org.catalyst.model.Event.EventSummary;
import org.catalyst.model.beneficiary.Beneficiary;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.AssistanceCategoryRepository;
import org.catalyst.repo.AssistanceRepository;
import org.catalyst.repo.AssistanceRepository.EventAssistanceRow;
import org.catalyst.repo.BeneficiaryRepository;
import org.catalyst.repo.EventRepository;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public final class BeneficiaryService {

    private final BeneficiaryRepository beneficiaryRepository;
    private final AssistanceRepository assistanceRepository;
    private final AssistanceCategoryRepository categoryRepository;
    private final EventService eventService = new EventService(new EventRepository());

    public BeneficiaryService() {
        this(
                new BeneficiaryRepository(),
                new AssistanceRepository()
        );
    }

    public BeneficiaryService(
            BeneficiaryRepository beneficiaryRepository,
            AssistanceRepository assistanceRepository) {
        this(beneficiaryRepository, assistanceRepository, new AssistanceCategoryRepository());
    }

    public BeneficiaryService(
            BeneficiaryRepository beneficiaryRepository,
            AssistanceRepository assistanceRepository,
            AssistanceCategoryRepository categoryRepository) {

        this.beneficiaryRepository =
                Objects.requireNonNull(beneficiaryRepository);

        this.assistanceRepository =
                Objects.requireNonNull(assistanceRepository);
        this.categoryRepository = Objects.requireNonNull(categoryRepository);
    }

    public Beneficiary getBeneficiaryById(User actor, int beneficiaryID) throws SQLException {
        requireOfficer(actor);
        if (beneficiaryID <= 0) {
            throw new IllegalArgumentException("Choose a saved beneficiary.");
        }
        return beneficiaryRepository.findById(beneficiaryID)
                .orElseThrow(() -> new IllegalArgumentException("The beneficiary does not exist."));
    }

    public List<String> getAssistanceCategories(User actor) throws SQLException {
        requireOfficer(actor);
        return categoryRepository.findAllNames();
    }

    public List<EventSummary> listAssistanceEvents(User actor) throws SQLException {
        requireOfficer(actor);
        return eventService.listUpcomingEvents();
    }

    public List<EventSummary> listEventsWithAssistance(User actor)
            throws SQLException {
        requireOfficer(actor);
        return assistanceRepository.findEventsWithAssistance();
    }

    public List<EventAssistanceRow> viewAssistanceByEvent(
            User actor,
            int eventID) throws SQLException {
        requireOfficer(actor);
        return assistanceRepository.findByEventId(eventID);
    }

    public void createBeneficiary(
            User actor,
            Beneficiary beneficiary) throws SQLException {

        requireOfficer(actor);

        beneficiaryRepository.create(beneficiary);
    }

    public void updateBeneficiary(
            User actor,
            Beneficiary beneficiary) throws SQLException {

        requireOfficer(actor);

        // Updates beneficiary details without touching assistance records.
        beneficiaryRepository.update(beneficiary);
    }

    public List<Beneficiary> searchBeneficiaries(
            User actor,
            String keyword) throws SQLException {

        requireOfficer(actor);

        return beneficiaryRepository.search(keyword);
    }

    public void recordAssistance(
            User actor,
            Beneficiary beneficiary,
            AssistanceRecord record) throws SQLException {

        recordAssistance(actor, beneficiary, record, null);
    }

    public void recordAssistance(
            User actor,
            Beneficiary beneficiary,
            AssistanceRecord record,
            Integer campaignID) throws SQLException {

        requireOfficer(actor);
        requireBeneficiary(beneficiary);

        assistanceRepository.create(
                beneficiary.getBeneficiaryID(),
                record,
                campaignID
        );
    }

    public List<AssistanceRecord> viewAssistanceHistory(
            User actor,
            Beneficiary beneficiary) throws SQLException {

        requireOfficer(actor);
        requireBeneficiary(beneficiary);

        List<AssistanceRecord> history =
                assistanceRepository.findByBeneficiaryId(
                        beneficiary.getBeneficiaryID()
                );

        beneficiary.replaceAssistanceHistory(history);

        return history;
    }

    public void approveAssistance(
            User actor,
            Beneficiary beneficiary,
            int recordID) throws SQLException {

        requireOfficer(actor);
        Beneficiary savedBeneficiary = requireBeneficiary(beneficiary);
        AssistanceRecord record =
                requireAssistanceForBeneficiary(savedBeneficiary, recordID);

        record.approve();
        assistanceRepository.approvePending(
                recordID,
                savedBeneficiary.getBeneficiaryID()
        );
    }

    public void rejectAssistance(
            User actor,
            Beneficiary beneficiary,
            int recordID) throws SQLException {

        requireOfficer(actor);
        Beneficiary savedBeneficiary = requireBeneficiary(beneficiary);
        AssistanceRecord record =
                requireAssistanceForBeneficiary(savedBeneficiary, recordID);

        record.reject();
        assistanceRepository.rejectPending(
                recordID,
                savedBeneficiary.getBeneficiaryID()
        );
    }

    public void confirmDelivery(
            User actor,
            Beneficiary beneficiary,
            int recordID,
            LocalDate deliveryDate) throws SQLException {

        requireOfficer(actor);
        Beneficiary savedBeneficiary = requireBeneficiary(beneficiary);
        AssistanceRecord record =
                requireAssistanceForBeneficiary(savedBeneficiary, recordID);

        record.distribute(
                savedBeneficiary,
                deliveryDate,
                confirmation -> assistanceRepository.confirmDelivery(
                        recordID,
                        savedBeneficiary.getBeneficiaryID(),
                        deliveryDate,
                        confirmation
                )
        );
    }

    public void evaluateAssistance(
            User actor,
            Beneficiary beneficiary,
            int recordID,
            ImpactEvaluation evaluation) throws SQLException {

        requireOfficer(actor);
        if (evaluation == null || evaluation.evaluationID() != 0) {
            throw new IllegalArgumentException(
                    "Provide a new impact evaluation."
            );
        }

        Beneficiary savedBeneficiary = requireBeneficiary(beneficiary);
        AssistanceRecord record =
                requireAssistanceForBeneficiary(savedBeneficiary, recordID);
        AssistanceStatus expectedStatus = record.getStatus();

        record.evaluate(evaluation);
        assistanceRepository.saveEvaluation(
                recordID,
                savedBeneficiary.getBeneficiaryID(),
                expectedStatus,
                evaluation
        );
    }

    public List<ImpactEvaluation> viewImpactEvaluations(
            User actor,
            Beneficiary beneficiary,
            int recordID) throws SQLException {

        requireOfficer(actor);
        Beneficiary savedBeneficiary = requireBeneficiary(beneficiary);
        requireAssistanceForBeneficiary(savedBeneficiary, recordID);

        return assistanceRepository.findEvaluations(
                recordID,
                savedBeneficiary.getBeneficiaryID()
        );
    }

    public void addNote(
            User actor,
            AssistanceRecord record,
            String notes) throws SQLException {

        requireOfficer(actor);

        if (record == null || record.getRecordID() <= 0) {
            throw new IllegalArgumentException(
                    "Choose a saved assistance record."
            );
        }

        String updatedNotes = assistanceRepository.appendNote(
                record.getRecordID(),
                notes
        );

        // Change the Java object only after the database update succeeds.
        record.setNotes(updatedNotes);
    }

    private Beneficiary requireBeneficiary(
            Beneficiary beneficiary) throws SQLException {

        if (beneficiary == null
                || beneficiary.getBeneficiaryID() <= 0) {

            throw new IllegalArgumentException(
                    "Choose a saved beneficiary."
            );
        }

        return beneficiaryRepository.findById(
                beneficiary.getBeneficiaryID()
        ).orElseThrow(() -> new IllegalArgumentException(
                "The beneficiary does not exist."
        ));
    }

    private AssistanceRecord requireAssistanceForBeneficiary(
            Beneficiary beneficiary,
            int recordID) throws SQLException {

        if (recordID <= 0) {
            throw new IllegalArgumentException(
                    "Choose a saved assistance record."
            );
        }

        return assistanceRepository.findByIdForBeneficiary(
                recordID,
                beneficiary.getBeneficiaryID()
        ).orElseThrow(() -> new IllegalArgumentException(
                "The assistance record does not belong to this beneficiary."
        ));
    }

    private void requireOfficer(User actor) {
        if (actor == null || actor.getId() <= 0) {
            throw new SecurityException(
                    "Sign in with a beneficiary officer account."
            );
        }

        // Database-backed account-status checks will be added during integration.
        if (actor.getUserType() != UserType.BENEFICIARY_OFFICER) {
            throw new SecurityException(
                    "A beneficiary officer account is required."
            );
        }
    }
}
