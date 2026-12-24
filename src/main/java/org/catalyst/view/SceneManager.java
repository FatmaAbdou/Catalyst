package org.catalyst.view;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.catalyst.model.beneficiary.Beneficiary;
import org.catalyst.model.payment.*;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.DonationRepository;
import org.catalyst.repo.EventRegistrationRepository;
import org.catalyst.repo.EventRepository;
import org.catalyst.repo.MessageLog;
import org.catalyst.repo.RecipientDirectory;
import org.catalyst.repo.UserRepository;
import org.catalyst.repo.VolunteerRepository;
import org.catalyst.service.*;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;

/** Loads the application's FXML views and shares the current login session. */
public final class SceneManager {
    private final Stage stage;
    private final EventService eventService = new EventService(new EventRepository());
    private final EventRegistrationService eventRegistrationService =
            new EventRegistrationService(new EventRegistrationRepository());
    private Scene scene;
    private final UserRepository userRepository = new UserRepository();
    private final PasswordHasher passwordHasher = new PasswordHasher();
    private final AuthService authService = new AuthService(userRepository, passwordHasher);
    private final AdminOperations adminOperations =
            new AdminProtectionProxy(this::getCurrentUser, userRepository, passwordHasher);
    private final BeneficiaryService beneficiaryService = new BeneficiaryService();
    private final VolunteerRepository volunteerRepository = new VolunteerRepository();
    private final VolunteerService volunteerService = new VolunteerService(volunteerRepository);
    private final AssignmentService assignmentService = new AssignmentService(volunteerRepository);
    private final DonationRepository donationRepository = new DonationRepository();

    private final Map<PaymentMethod, PaymentStrategy> paymentStrategies = Map.of(
            PaymentMethod.CASH, new CashPayment(),
            PaymentMethod.CHECK, new CheckPayment(),
            PaymentMethod.CARD, new CardAdapter(new CardPayment()),
            PaymentMethod.INSTAPAY, new InstaPayAdapter(new InstaPayPayment("catalyst@instapay"))
    );

    private final RecipientDirectory communicationRecipientDirectory =
            new RecipientDirectory();

    private final MessageLog communicationMessageLog = new MessageLog();

    private final CommunicationService communicationService =
            new CommunicationService(
                    communicationRecipientDirectory,
                    communicationMessageLog
            );

    private final DonationFacade donationFacade = new DonationFacade(
            donationRepository,
            paymentStrategies,
            new CommunicationNotifierAdapter(communicationService, donationRepository),
            "Catalyst",
            donationRepository
    );

    private User currentUser;
    private Beneficiary selectedBeneficiary;
    private boolean beneficiaryFormReturnsToDetails;

    public SceneManager(Stage stage) {
        this.stage = stage;
        assignmentService.addObserver(new VolunteerNotificationObserver(volunteerRepository));
    }

    public AuthService getAuthService() {
        return authService;
    }

    public BeneficiaryService getBeneficiaryService() {
        return beneficiaryService;
    }

    public boolean canManageBeneficiaries() {
        return currentUser != null
                && currentUser.getId() > 0
                && currentUser.getUserType() == UserType.BENEFICIARY_OFFICER;
    }

    public Stage getStage() {
        return stage;
    }

    public VolunteerService getVolunteerService() {
        return volunteerService;
    }

    public AssignmentService getAssignmentService() {
        return assignmentService;
    }

    public DonationFacade getDonationFacade() {
        return donationFacade;
    }

    public Map<PaymentMethod, PaymentStrategy> getPaymentStrategies() {
        return paymentStrategies;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public DonationRepository getDonationRepository() {
        return donationRepository;
    }

    public CommunicationService getCommunicationService() {
        return communicationService;
    }

    public boolean canManageCommunications() {
        return currentUser != null && currentUser.getId() > 0;
    }

    public void setCurrentUser(User currentUser) {
        this.currentUser = currentUser;
        this.selectedBeneficiary = null;
        this.beneficiaryFormReturnsToDetails = false;
    }

    public Beneficiary getSelectedBeneficiary() {
        return selectedBeneficiary;
    }

    public void showWelcome() throws IOException {
        show("welcome.fxml");
    }

    public void showSignUp() throws IOException {
        show("signup.fxml");
    }

    public void showLogin() throws IOException {
        show("login.fxml");
    }

    public void showBeneficiaryList() throws IOException {
        requireBeneficiaryOfficer();
        selectedBeneficiary = null;
        beneficiaryFormReturnsToDetails = false;
        show("beneficiary-list.fxml");
    }

    public void showCreateBeneficiary() throws IOException {
        requireBeneficiaryOfficer();
        selectedBeneficiary = null;
        beneficiaryFormReturnsToDetails = false;
        show("beneficiary-form.fxml");
    }

    public void showEditBeneficiary(Beneficiary beneficiary) throws IOException {
        showEditBeneficiary(beneficiary, false);
    }

    public void showEditBeneficiaryFromDetails(Beneficiary beneficiary) throws IOException {
        showEditBeneficiary(beneficiary, true);
    }

    private void showEditBeneficiary(Beneficiary beneficiary, boolean returnToDetails)
            throws IOException {
        requireBeneficiaryOfficer();
        requireSavedBeneficiary(beneficiary);
        selectedBeneficiary = beneficiary;
        beneficiaryFormReturnsToDetails = returnToDetails;
        show("beneficiary-form.fxml");
    }

    public void returnFromBeneficiaryForm(Beneficiary beneficiary) throws IOException {
        if (beneficiaryFormReturnsToDetails && beneficiary != null) {
            showBeneficiaryDetails(beneficiary);
        } else {
            showBeneficiaryList();
        }
    }

    public void showBeneficiaryDetails(Beneficiary beneficiary) throws IOException {
        requireBeneficiaryOfficer();
        requireSavedBeneficiary(beneficiary);
        selectedBeneficiary = beneficiary;
        beneficiaryFormReturnsToDetails = false;
        show("beneficiary-details.fxml");
    }

    public void showRecordAssistance(Beneficiary beneficiary) throws IOException {
        requireBeneficiaryOfficer();
        requireSavedBeneficiary(beneficiary);
        selectedBeneficiary = beneficiary;
        beneficiaryFormReturnsToDetails = false;
        show("record-assistance.fxml");
    }

    private void requireSavedBeneficiary(Beneficiary beneficiary) {
        if (beneficiary == null || beneficiary.getBeneficiaryID() <= 0) {
            throw new IllegalArgumentException("Select a saved beneficiary.");
        }
    }

    private void requireBeneficiaryOfficer() {
        if (!canManageBeneficiaries()) {
            throw new SecurityException("Sign in with a beneficiary officer account.");
        }
    }

    public AdminOperations getAdminOperations() {
        return adminOperations;
    }

    public void showAdminDashboard() throws IOException {
        if (currentUser == null || currentUser.getId() <= 0
                || currentUser.getUserType() != UserType.ADMINISTRATOR) {
            throw new SecurityException("Sign in as an administrator.");
        }
        show("admin.fxml");
    }

    public void showVolunteerDashboard() throws IOException {
        show("volunteer.fxml");
    }

    public void showCoordinatorDashboard() throws IOException {
        show("coordinator.fxml");
    }

    public void showDonation() throws IOException {
        show("donation.fxml");
    }

    /** Opens a read-only receipt screen without loading the donation workflow. */
    public void showDonationReceipt(String receiptText) throws IOException {
        if (currentUser == null || currentUser.getId() <= 0
                || currentUser.getUserType() != UserType.DONOR) {
            throw new SecurityException("Sign in as the donor who owns this receipt.");
        }
        if (receiptText == null || receiptText.isBlank()) {
            throw new IllegalArgumentException("The selected receipt is unavailable.");
        }
        Object controller = show("receipt-view.fxml");
        if (!(controller instanceof org.catalyst.controller.ReceiptViewController receiptController)) {
            throw new IOException("The receipt view could not be initialized.");
        }
        receiptController.setReceiptText(receiptText);
    }

    public EventRegistrationService getEventRegistrationService() {
        return eventRegistrationService;
    }

    public boolean canBrowseEvents() {
        return eventRegistrationService.canRegister(currentUser);
    }

    public void showEventRegistration() throws IOException {
        if (!canBrowseEvents()) {
            throw new SecurityException("Sign in as a donor or volunteer.");
        }
        show("event-registration.fxml");
    }

    public void showCommunication() throws IOException {
        if (!canManageCommunications()) {
            throw new SecurityException("You do not have permission to manage communications.");
        }
        show("communication.fxml");
    }

    private Object show(String fileName) throws IOException {
        var viewResource = getClass().getResource("/org/catalyst/view/" + fileName);
        if (viewResource == null) {
            throw new IOException("View resource not found: " + fileName);
        }
        FXMLLoader loader = new FXMLLoader(viewResource);
        loader.setControllerFactory(controllerType -> {
            try {
                return controllerType.getDeclaredConstructor(SceneManager.class).newInstance(this);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Could not create view controller.", exception);
            }
        });

        Parent root = loader.load();
        if (scene == null) {
            scene = new Scene(root, 1100, 760);
            scene.getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/org/catalyst/view/theme.css")).toExternalForm());
            stage.setTitle("Catalyst | Community support");
            stage.setMinWidth(700);
            stage.setMinHeight(560);
            stage.setScene(scene);
            stage.show();
            stage.setMaximized(true);
        } else {
            scene.setRoot(root);
        }
        return loader.getController();
    }

    public EventService getEventService() {
        return eventService;
    }

    public boolean canManageEvents() {
        return currentUser != null
                && currentUser.getId() > 0
                && currentUser.getUserType() == UserType.EVENT_ORGANIZER;
    }

    public void showEventOrganizer() throws IOException {
        if (!canManageEvents()) {
            throw new SecurityException("Sign in with an event organizer account.");
        }
        show("event-organizer.fxml");
    }

    // just for testing
    public void previewEventOrganizer() throws IOException {
        show("event-organizer.fxml");
    }
}
