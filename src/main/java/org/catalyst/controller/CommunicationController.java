package org.catalyst.controller;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TabPane;
import javafx.scene.layout.VBox;
import javafx.collections.transformation.FilteredList;

import org.catalyst.model.communication.CommunicationCommandInvoker;
import org.catalyst.model.communication.CommunicationStrategy;
import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.communication.EmailChannel;
import org.catalyst.model.communication.FailOnceDemoChannel;
import org.catalyst.model.communication.FacebookChannel;
import org.catalyst.model.communication.InstagramChannel;
import org.catalyst.model.communication.Message;
import org.catalyst.model.communication.Recipient;
import org.catalyst.model.communication.RetryMessageCommand;
import org.catalyst.model.communication.SMSChannel;
import org.catalyst.model.user.UserType;
import org.catalyst.service.CommunicationService;
import org.catalyst.view.SceneManager;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Controller for searchable recipient selection, delivery, retry, and scoped history. */
public class CommunicationController {
    @FXML private TabPane communicationTabs;
    @FXML private ComboBox<String> operationCombo;
    @FXML private ComboBox<String> channelCombo;
    @FXML private ComboBox<String> roleCombo;
    @FXML private TextField recipientSearchField;
    @FXML private ListView<Recipient> recipientList;
    @FXML private Label selectedRecipientLabel;
    @FXML private VBox individualRecipientBox;
    @FXML private VBox broadcastRoleBox;
    @FXML private VBox channelBox;
    @FXML private VBox subjectBox;
    @FXML private TextField subjectField;
    @FXML private TextArea bodyArea;
    @FXML private Label bodyLabel;
    @FXML private Label statusLabel;
    @FXML private TextField historyRecipientFilter;
    @FXML private ComboBox<String> historyStatusFilter;
    @FXML private ListView<String> historyList;

    private final SceneManager sceneManager;
    private final CommunicationCommandInvoker invoker = new CommunicationCommandInvoker();
    private final ObservableList<Recipient> recipients = FXCollections.observableArrayList();
    private FilteredList<Recipient> filteredRecipients;
    private final List<DeliveryResult> historyResults = new ArrayList<>();
    private CommunicationService communicationService;
    private Message lastMessage;
    private DeliveryResult lastResult;
    private boolean lastWasBroadcast;
    private int lastSingleCommunicationId;

    public CommunicationController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
    }

    @FXML
    public void initialize() {
        communicationService = sceneManager.getCommunicationService();

        operationCombo.setItems(FXCollections.observableArrayList(
                "Individual message", "Role broadcast", "Public post"));
        operationCombo.setValue("Individual message");

        roleCombo.setItems(FXCollections.observableArrayList(
                "DONOR", "VOLUNTEER", "DONATION_OFFICER", "VOLUNTEER_COORDINATOR",
                "EVENT_ORGANIZER", "BENEFICIARY_OFFICER", "ADMINISTRATOR"));

        historyStatusFilter.setItems(FXCollections.observableArrayList(
                "All statuses", "SENT", "FAILED", "PENDING"));
        historyStatusFilter.setValue("All statuses");

        filteredRecipients = new FilteredList<>(recipients, recipient -> true);
        recipientList.setItems(filteredRecipients);
        recipientList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Recipient recipient, boolean empty) {
                super.updateItem(recipient, empty);
                if (empty || recipient == null) {
                    setText(null);
                } else {
                    String email = recipient.getEmail() == null ? "No email" : recipient.getEmail();
                    setText(recipient.getName() + "  ·  " + email);
                }
            }
        });
        recipientList.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> {
                    if (selected == null) selectedRecipientLabel.setText("No recipient selected");
                    else selectedRecipientLabel.setText("Selected: " + selected.getName()
                            + (selected.getEmail() == null ? "" : " (" + selected.getEmail() + ")"));
                });
        recipientSearchField.textProperty().addListener((observable, oldValue, newValue) -> filterRecipients(newValue));
        historyRecipientFilter.textProperty().addListener((observable, oldValue, newValue) -> applyHistoryFilters());
        historyStatusFilter.setOnAction(event -> applyHistoryFilters());
        operationCombo.setOnAction(event -> updateFields());

        updateFields();
        loadRecipients();
        loadHistory();
    }

    private void updateFields() {
        String operation = operationCombo.getValue();
        boolean individual = "Individual message".equals(operation);
        boolean broadcast = "Role broadcast".equals(operation);
        boolean publicPost = "Public post".equals(operation);

        setVisibleAndManaged(individualRecipientBox, individual);
        setVisibleAndManaged(broadcastRoleBox, broadcast);
        setVisibleAndManaged(channelBox, true);
        setVisibleAndManaged(subjectBox, true);
        recipientList.getSelectionModel().clearSelection();
        selectedRecipientLabel.setText("No recipient selected");

        if (publicPost) {
            channelCombo.setItems(FXCollections.observableArrayList("Facebook", "Instagram"));
            channelCombo.setValue("Facebook");
        } else {
            channelCombo.setItems(FXCollections.observableArrayList(
                    "Preferred", "Email", "SMS", "Demo – Half Fail, Retry Succeeds"));
            channelCombo.setValue("Preferred");
        }
    }

    private void setVisibleAndManaged(VBox box, boolean visible) {
        box.setVisible(visible);
        box.setManaged(visible);
    }

    private void loadRecipients() {
        try {
            recipients.setAll(communicationService.findRecipientsByRole(null));
            filterRecipients(recipientSearchField.getText());
        } catch (SQLException exception) {
            showStatus("Could not load recipients: " + exception.getMessage());
        }
    }

    private void filterRecipients(String query) {
        if (filteredRecipients == null) return;
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        filteredRecipients.setPredicate(recipient -> {
            if (normalized.isEmpty()) return true;
            String name = recipient.getName() == null ? "" : recipient.getName().toLowerCase(Locale.ROOT);
            String email = recipient.getEmail() == null ? "" : recipient.getEmail().toLowerCase(Locale.ROOT);
            return name.contains(normalized) || email.contains(normalized);
        });
    }

    @FXML
    private void handleSend() {
        try {
            String operation = operationCombo.getValue();
            String subject = subjectField.getText() == null ? "" : subjectField.getText().trim();
            String body = bodyArea.getText() == null ? "" : bodyArea.getText().trim();
            if (body.isBlank()) {
                showStatus("Please enter a message body.");
                return;
            }
            if (sceneManager.getCurrentUser() == null || sceneManager.getCurrentUser().getId() <= 0) {
                showStatus("Sign in before sending a communication.");
                return;
            }

            communicationService.setStrategy(createStrategy());
            Message message = new Message((int) (System.currentTimeMillis() % Integer.MAX_VALUE), subject, body);

            if ("Individual message".equals(operation)) {
                Recipient selected = recipientList.getSelectionModel().getSelectedItem();
                if (selected == null) {
                    showStatus("Search for and select a recipient before sending.");
                    return;
                }
                message.addRecipient(selected);
                executeSendCommand(message, false);
            } else if ("Role broadcast".equals(operation)) {
                sendBroadcast(message);
            } else if ("Public post".equals(operation)) {
                executeSendCommand(message, false);
            } else {
                showStatus("Select a valid communication operation.");
            }
        } catch (SQLException exception) {
            showStatus("Could not load recipient information: " + exception.getMessage());
        } catch (IllegalArgumentException | IllegalStateException exception) {
            showStatus(exception.getMessage());
        }
    }

    private void sendBroadcast(Message message) throws SQLException {
        String role = roleCombo.getValue();
        if (role == null || role.isBlank()) {
            showStatus("Select a recipient role.");
            return;
        }
        List<Recipient> roleRecipients = communicationService.findRecipientsByRole(role);
        if (roleRecipients.isEmpty()) {
            showStatus("No active recipients found for this role.");
            return;
        }
        roleRecipients.forEach(message::addRecipient);
        executeSendCommand(message, true);
    }

    private void executeSendCommand(Message message, boolean broadcast) {
        int senderId = sceneManager.getCurrentUser().getId();
        lastMessage = message;
        lastWasBroadcast = broadcast;
        lastResult = communicationService.send(message, senderId, broadcast);
        lastSingleCommunicationId = communicationService.getLastCommunicationId();
        displayResult(lastResult);
    }

    private CommunicationStrategy createStrategy() {
        String channel = channelCombo.getValue();
        if (channel == null || "Preferred".equals(channel)) return null;
        return switch (channel) {
            case "Email" -> new EmailChannel();
            case "SMS" -> new SMSChannel();
            case "Demo – Half Fail, Retry Succeeds" -> new FailOnceDemoChannel();
            case "Facebook" -> new FacebookChannel("Catalyst");
            case "Instagram" -> new InstagramChannel("Catalyst");
            default -> throw new IllegalArgumentException("Select a valid communication channel.");
        };
    }

    @FXML
    private void handleRetry() {
        if (lastMessage == null || lastResult == null) {
            showStatus("There is no message to retry in this session.");
            return;
        }
        if (sceneManager.getCurrentUser() == null || sceneManager.getCurrentUser().getId() <= 0) {
            showStatus("Sign in before retrying a communication.");
            return;
        }

        int senderId = sceneManager.getCurrentUser().getId();
        if (lastWasBroadcast) {
            if (lastResult.isSuccess()) {
                showStatus("There are no failed broadcast deliveries to retry.");
                return;
            }
            // A null original attempt ID explicitly selects the failed-recipient broadcast retry path,
            // including broadcasts that happened to contain only one recipient.
            invoker.setCommand(new RetryMessageCommand(communicationService, lastMessage, (Integer) null, senderId));
        } else {
            if (!"FAILED".equalsIgnoreCase(lastResult.getStatus())) {
                showStatus("Only a failed individual delivery can be retried.");
                return;
            }
            if (lastSingleCommunicationId <= 0) {
                showStatus("The original failed delivery record is unavailable, so it cannot be retried.");
                return;
            }
            invoker.setCommand(new RetryMessageCommand(
                    communicationService, lastMessage, lastSingleCommunicationId, senderId));
        }

        try {
            lastResult = invoker.executeCommand();
            if (!lastWasBroadcast) lastSingleCommunicationId = communicationService.getLastCommunicationId();
            displayResult(lastResult);
        } catch (IllegalStateException exception) {
            showStatus(exception.getMessage());
        }
    }

    @FXML
    private void handleRefreshHistory() { loadHistory(); }

    private void loadHistory() {
        try {
            if (sceneManager.getCurrentUser() == null || sceneManager.getCurrentUser().getId() <= 0) {
                historyResults.clear();
                historyList.getItems().clear();
                showStatus("Sign in to view your communication history.");
                return;
            }
            boolean administrator = sceneManager.getCurrentUser().getUserType() == UserType.ADMINISTRATOR;
            historyResults.clear();
            historyResults.addAll(communicationService.getHistory(
                    sceneManager.getCurrentUser().getId(), administrator));
            applyHistoryFilters();
        } catch (SQLException exception) {
            showStatus("Could not load communication history: " + exception.getMessage());
        }
    }

    private void applyHistoryFilters() {
        if (historyList == null) return;
        String recipientQuery = historyRecipientFilter == null || historyRecipientFilter.getText() == null
                ? "" : historyRecipientFilter.getText().trim().toLowerCase(Locale.ROOT);
        String selectedStatus = historyStatusFilter == null ? "All statuses" : historyStatusFilter.getValue();
        if (selectedStatus == null) selectedStatus = "All statuses";

        List<String> visibleRows = new ArrayList<>();
        for (DeliveryResult result : historyResults) {
            if (!"All statuses".equalsIgnoreCase(selectedStatus)
                    && !selectedStatus.equalsIgnoreCase(result.getStatus())) continue;

            String party = historyPartyLabel(result);
            String searchable = (party + " " + result.getCounterpartyEmail()).toLowerCase(Locale.ROOT);
            if (!recipientQuery.isEmpty() && !searchable.contains(recipientQuery)) continue;

            String subject = result.getSubject() == null || result.getSubject().isBlank()
                    ? "(no subject)" : result.getSubject();
            String error = result.getErrorMessage() == null || result.getErrorMessage().isBlank()
                    ? "" : " | " + result.getErrorMessage();
            visibleRows.add(result.getTimestamp() + " | " + result.getDirection()
                    + " | " + result.getChannel() + " | " + party
                    + " | " + subject + " | " + result.getStatus() + error);
        }
        historyList.setItems(FXCollections.observableArrayList(visibleRows));
    }

    private String historyPartyLabel(DeliveryResult result) {
        return switch (result.getDirection()) {
            case "SENT" -> "To: " + result.getCounterparty();
            case "RECEIVED" -> "From: " + result.getCounterparty();
            default -> result.getCounterparty();
        };
    }

    private void displayResult(DeliveryResult result) {
        if (result == null) {
            showStatus("The communication operation returned no result.");
            return;
        }
        showStatus(result.getStatus() + " - "
                + (result.getErrorMessage() == null ? "Operation completed." : result.getErrorMessage()));
        loadHistory();
    }

    private void showStatus(String message) {
        if (statusLabel != null) statusLabel.setText(message == null ? "" : message);
    }
}
