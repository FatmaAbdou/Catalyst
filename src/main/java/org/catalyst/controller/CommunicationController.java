package org.catalyst.controller;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

import org.catalyst.model.communication.CommunicationCommandInvoker;
import org.catalyst.model.communication.CommunicationStrategy;
import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.communication.EmailChannel;
import org.catalyst.model.communication.FacebookChannel;
import org.catalyst.model.communication.InstagramChannel;
import org.catalyst.model.communication.Message;
import org.catalyst.model.communication.Recipient;
import org.catalyst.model.communication.RetryMessageCommand;
import org.catalyst.model.communication.SendMessageCommand;
import org.catalyst.model.communication.SMSChannel;
import org.catalyst.service.CommunicationService;
import org.catalyst.view.SceneManager;

import java.sql.SQLException;
import java.util.List;

public class CommunicationController {

    @FXML private ComboBox<String> operationCombo;
    @FXML private ComboBox<String> channelCombo;
    @FXML private ComboBox<String> roleCombo;
    @FXML private TextField recipientIdField;
    @FXML private TextField subjectField;
    @FXML private TextArea bodyArea;
    @FXML private Label statusLabel;
    @FXML private ListView<String> historyList;

    private final SceneManager sceneManager;
    private final CommunicationCommandInvoker invoker =
            new CommunicationCommandInvoker();

    private CommunicationService communicationService;
    private Message lastMessage;

    public CommunicationController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
    }

    @FXML
    public void initialize() {
        communicationService = sceneManager.getCommunicationService();

        operationCombo.setItems(FXCollections.observableArrayList(
                "Individual message",
                "Role broadcast",
                "Public post"
        ));
        operationCombo.setValue("Individual message");

        roleCombo.setItems(FXCollections.observableArrayList(
                "DONOR",
                "VOLUNTEER",
                "DONATION_OFFICER",
                "VOLUNTEER_COORDINATOR",
                "EVENT_ORGANIZER",
                "BENEFICIARY_OFFICER",
                "ADMINISTRATOR"
        ));

        operationCombo.setOnAction(event -> updateFields());
        updateFields();

        loadHistory();
    }

    private void updateFields() {
        String operation = operationCombo.getValue();

        boolean individual = "Individual message".equals(operation);
        boolean broadcast = "Role broadcast".equals(operation);
        boolean publicPost = "Public post".equals(operation);

        recipientIdField.setDisable(!individual);
        roleCombo.setDisable(!broadcast);

        if (publicPost) {
            channelCombo.setItems(FXCollections.observableArrayList(
                    "Facebook", "Instagram"
            ));
            channelCombo.setValue("Facebook");
        } else {
            channelCombo.setItems(FXCollections.observableArrayList(
                    "Preferred", "Email", "SMS"
            ));
            channelCombo.setValue("Preferred");
        }
    }

    @FXML
    private void handleSend() {
        try {
            String operation = operationCombo.getValue();
            String subject = subjectField.getText().trim();
            String body = bodyArea.getText().trim();

            if (body.isBlank()) {
                showStatus("Please enter a message body.");
                return;
            }

            communicationService.setStrategy(createStrategy());

            Message message = new Message(
                    (int) (System.currentTimeMillis() % Integer.MAX_VALUE),
                    subject,
                    body
            );

            if ("Individual message".equals(operation)) {
                sendIndividual(message);
            } else if ("Role broadcast".equals(operation)) {
                sendBroadcast(message);
            } else if ("Public post".equals(operation)) {
                sendPublicPost(message);
            }

        } catch (NumberFormatException exception) {
            showStatus("Please enter a valid recipient ID.");
        } catch (SQLException exception) {
            showStatus("Could not load recipient information: "
                    + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            showStatus(exception.getMessage());
        }
    }

    private void sendIndividual(Message message) throws SQLException {
        String idText = recipientIdField.getText().trim();

        if (idText.isBlank()) {
            showStatus("Enter the recipient's user ID.");
            return;
        }

        int recipientId = Integer.parseInt(idText);
        Recipient recipient =
                communicationService.findRecipientById(recipientId);

        if (recipient == null) {
            showStatus("Recipient not found.");
            return;
        }

        message.addRecipient(recipient);
        executeSendCommand(message);
    }

    private void sendBroadcast(Message message) throws SQLException {
        String role = roleCombo.getValue();

        if (role == null || role.isBlank()) {
            showStatus("Select a recipient role.");
            return;
        }

        List<Recipient> recipients =
                communicationService.findRecipientsByRole(role);

        if (recipients.isEmpty()) {
            showStatus("No active recipients found for this role.");
            return;
        }

        for (Recipient recipient : recipients) {
            message.addRecipient(recipient);
        }

        executeSendCommand(message);
    }

    private void sendPublicPost(Message message) {
        executeSendCommand(message);
    }

    private void executeSendCommand(Message message) {
        lastMessage = message;

        invoker.setCommand(
                new SendMessageCommand(communicationService, message)
        );

        displayResult(invoker.executeCommand());
    }

    private CommunicationStrategy createStrategy() {
        String channel = channelCombo.getValue();

        if (channel == null || "Preferred".equals(channel)) {
            return null;
        }

        return switch (channel) {
            case "Email" -> new EmailChannel();
            case "SMS" -> new SMSChannel();
            case "Facebook" -> new FacebookChannel("Catalyst");
            case "Instagram" -> new InstagramChannel("Catalyst");
            default -> throw new IllegalArgumentException(
                    "Select a valid communication channel."
            );
        };
    }

    
@FXML
private void handleRetry() {
    if (lastMessage == null) {
        showStatus("There is no message to retry in this session.");
        return;
    }

    int originalCommunicationId =
            communicationService.getLastCommunicationId();

    if (originalCommunicationId <= 0) {
        showStatus(
                "This message cannot be retried because its original "
                        + "communication record is unavailable. "
                        + "Broadcast retries are not supported yet."
        );
        return;
    }

    invoker.setCommand(
            new RetryMessageCommand(
                    communicationService,
                    lastMessage,
                    originalCommunicationId
            )
    );

    displayResult(invoker.executeCommand());
}

    @FXML
    private void handleRefreshHistory() {
        loadHistory();
    }

    private void loadHistory() {
        try {
            List<DeliveryResult> history =
                    communicationService.getHistory(0);

            historyList.getItems().clear();

            for (DeliveryResult result : history) {
                historyList.getItems().add(
                        result.getTimestamp()
                                + " | " + result.getChannel()
                                + " | " + result.getRecipient()
                                + " | " + result.getStatus()
                                + (result.getErrorMessage() == null
                                ? "" : " | " + result.getErrorMessage())
                );
            }

        } catch (SQLException exception) {
            showStatus("Could not load communication history: "
                    + exception.getMessage());
        }
    }

    private void displayResult(DeliveryResult result) {
        showStatus(
                result.getStatus() + " - "
                        + (result.getErrorMessage() == null
                        ? "Operation completed." : result.getErrorMessage())
        );

        loadHistory();
    }

    private void showStatus(String message) {
        statusLabel.setText(message);
    }

    @FXML
    private void handleBack() {
        try {
            sceneManager.showWelcome();
        } catch (Exception exception) {
            showStatus("Could not return to the previous screen.");
        }
    }
}
