package org.catalyst.model.beneficiary;
import org.catalyst.model.assistance.AssistanceRecord;
import org.catalyst.model.assistance.ImpactEvaluation;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;
import org.catalyst.service.BeneficiaryService;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public final class BeneficiaryOfficer extends User {

    private final BeneficiaryService beneficiaryService;

    // Preserves compatibility with the existing user factory.
    // This creates the account identity without connecting module operations.
    public BeneficiaryOfficer(
            String name,
            String email,
            String contactInfo) {

        super(name, email, contactInfo);
        this.beneficiaryService = null;
    }

    // Used when a service is supplied for testing or integration.
    public BeneficiaryOfficer(
            String name,
            String email,
            String contactInfo,
            BeneficiaryService beneficiaryService) {

        super(name, email, contactInfo);
        this.beneficiaryService =
                Objects.requireNonNull(beneficiaryService);
    }

    @Override
    public UserType getUserType() {
        return UserType.BENEFICIARY_OFFICER;
    }

    public void createBeneficiary(Beneficiary beneficiary) throws SQLException {
        service().createBeneficiary(this, beneficiary);
    }

    public void updateBeneficiary(Beneficiary beneficiary) throws SQLException {
        service().updateBeneficiary(this, beneficiary);
    }

    public List<Beneficiary> searchBeneficiaries(String keyword) throws SQLException {
        return service().searchBeneficiaries(this, keyword);
    }

    public void recordAssistance(
            Beneficiary beneficiary,
            AssistanceRecord record) throws SQLException {

        service().recordAssistance(this, beneficiary, record);
    }

    public List<AssistanceRecord> viewAssistanceHistory(
            Beneficiary beneficiary) throws SQLException {

        return service().viewAssistanceHistory(this, beneficiary);
    }

    public void addNote(AssistanceRecord record, String notes) throws SQLException {
        service().addNote(this, record, notes);
    }

    public void approveAssistance(
            Beneficiary beneficiary,
            int recordID) throws SQLException {
        service().approveAssistance(this, beneficiary, recordID);
    }

    public void rejectAssistance(
            Beneficiary beneficiary,
            int recordID) throws SQLException {
        service().rejectAssistance(this, beneficiary, recordID);
    }

    public void confirmDelivery(
            Beneficiary beneficiary,
            int recordID,
            LocalDate deliveryDate) throws SQLException {
        service().confirmDelivery(this, beneficiary, recordID, deliveryDate);
    }

    public void evaluateAssistance(
            Beneficiary beneficiary,
            int recordID,
            ImpactEvaluation evaluation) throws SQLException {
        service().evaluateAssistance(this, beneficiary, recordID, evaluation);
    }

    public List<ImpactEvaluation> viewImpactEvaluations(
            Beneficiary beneficiary,
            int recordID) throws SQLException {
        return service().viewImpactEvaluations(this, beneficiary, recordID);
    }

    private BeneficiaryService service() {
        if (beneficiaryService == null) {
            throw new IllegalStateException(
                    "Beneficiary management has not been connected."
            );
        }
        return beneficiaryService;
    }
}
