package org.catalyst.controller;

import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.catalyst.model.donation.DonationRequest;
import org.catalyst.model.donation.DonationTemplate;
import org.catalyst.model.donation.DonationType;
import org.catalyst.model.payment.PaymentMethod;
import org.catalyst.model.receipt.Receipt;
import org.catalyst.model.user.DonationOfficer;
import org.catalyst.model.user.Donor;
import org.catalyst.model.user.User;
import org.catalyst.service.DonationFacade;
import org.catalyst.view.SceneManager;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Reads the donation form, passes it to {@link DonationFacade}, and shows the receipt. */
public final class DonationController {
    private static final Logger LOGGER = Logger.getLogger(DonationController.class.getName());

    private final SceneManager sceneManager;
    private final DonationFacade donationFacade;
    private final User user;

    @FXML private VBox donorEmailSection;
    @FXML private TextField donorEmailField;
    @FXML private ComboBox<DonationType> typeBox;
    @FXML private VBox monetarySection;
    @FXML private TextField amountField;
    @FXML private ComboBox<PaymentMethod> methodBox;
    @FXML private VBox inKindSection;
    @FXML private TextField itemField;
    @FXML private TextField estimatedValueField;
    @FXML private TextField taxIdField;
    @FXML private CheckBox qrCodeBox;
    @FXML private Label messageLabel;
    @FXML private Button submitButton;
    @FXML private TextArea receiptArea;
    @FXML private VBox paymentDetailSection;
    @FXML private TextField paymentDetailField;
    @FXML private DonationHistoryController historyController;


    public DonationController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
        this.donationFacade = sceneManager.getDonationFacade();
        this.user = sceneManager.getCurrentUser();
    }

    @FXML
    private void initialize() {
        receiptArea.visibleProperty().bind(receiptArea.textProperty().isNotEmpty());
        receiptArea.managedProperty().bind(receiptArea.visibleProperty());
        amountField.setPromptText("Amount (" + DonationTemplate.CURRENCY + ")");

        boolean officer = user instanceof DonationOfficer;
        if (!officer && !(user instanceof Donor)) {
            setShown(donorEmailSection, false);
            setShown(monetarySection, false);
            setShown(inKindSection, false);
            typeBox.setDisable(true);
            submitButton.setDisable(true);
            setMessage("Log in as a donor or a donation officer to record a donation.", true);
            return;
        }

        // Donors give money by card or InstaPay; officers can record everything.
        setShown(donorEmailSection, officer);
        typeBox.getItems().setAll(officer ? List.of(DonationType.values()) : List.of(DonationType.MONETARY));
        typeBox.setValue(DonationType.MONETARY);
        setShown(typeBox, officer);
        methodBox.getItems().setAll(Arrays.stream(PaymentMethod.values())
                .filter(method -> officer || !method.isStaffOnly())
                .toList());
        methodBox.setValue(methodBox.getItems().get(0));

        typeBox.valueProperty().addListener((observable, oldValue, newValue) -> updateSections());
        methodBox.valueProperty().addListener((observable, oldValue, newValue) -> {
            paymentDetailField.clear();
            updateSections();
        });
        updateSections();
    }

    @FXML
    private void submitDonation() {
        setMessage("", false);
        receiptArea.clear();
        try {
            DonationRequest request = buildRequest();
            Receipt receipt = donationFacade.donate(request);
            receiptArea.setText(receipt.PrintReceipt());
            setMessage(donationFacade.isReceiptSent()
                    ? "Donation recorded. Receipt emailed to " + request.donorId() + " (simulated)."
                    : "Donation recorded, but the receipt email could not be sent.", false);
            clearForm();
            historyController.load();
        } catch (IllegalArgumentException exception) {
            setMessage(exception.getMessage(), true);
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not save the donation.", exception);
            setMessage("We could not save this donation right now. Please try again.", true);
        }
    }

    @FXML
    private void openWelcome() {
        try {
            sceneManager.showWelcome();
        } catch (IOException exception) {
            LOGGER.log(Level.SEVERE, "Could not open the welcome page.", exception);
            setMessage("The welcome page could not be opened.", true);
        }
    }

    private DonationRequest buildRequest() {
        String donorId = user instanceof Donor ? user.getEmail() : donorEmailField.getText().trim();
        String taxId = taxIdField.getText();
        boolean qrCode = qrCodeBox.isSelected();
        if (typeBox.getValue() == DonationType.MONETARY) {
            return DonationRequest.monetary(
        donorId, parseDecimal(amountField.getText(), "amount"), methodBox.getValue(),
        paymentDetailField.getText(), taxId, qrCode);

        }
        List<String> items = Arrays.stream(itemField.getText().split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
        return DonationRequest.inKind(
                donorId, items, parseDecimal(estimatedValueField.getText(), "estimated value"), taxId, qrCode);
    }

    private void updateSections() {
        boolean money = typeBox.getValue() == DonationType.MONETARY;
        setShown(monetarySection, money);
        setShown(inKindSection, !money);
        PaymentMethod method = methodBox.getValue();
        setShown(paymentDetailSection, money && method != PaymentMethod.CASH);
        paymentDetailField.setPromptText(switch (method) {
            case CASH -> "";
            case CHECK -> "Check number";
            case CARD -> "Card number";
            case INSTAPAY -> "InstaPay handle";
        });
    }

    /** Returns {@code null} for a blank field so the model can report missing values. */
    private BigDecimal parseDecimal(String text, String label) {
        String clean = text == null ? "" : text.trim().replace(",", "");
        if (clean.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(clean);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Enter a valid " + label + ".", exception);
        }
    }

    private void clearForm() {
        donorEmailField.clear();
        amountField.clear();
        itemField.clear();
        estimatedValueField.clear();
        taxIdField.clear();
        qrCodeBox.setSelected(false);
        paymentDetailField.clear();
    }

    private void setMessage(String message, boolean error) {
        messageLabel.getStyleClass().removeAll("error-message", "success-message");
        if (!message.isEmpty()) {
            messageLabel.getStyleClass().add(error ? "error-message" : "success-message");
        }
        messageLabel.setText(message);
    }

    private void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}