package org.catalyst.controller;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;
import org.catalyst.model.Event.EventSummary;
import org.catalyst.model.assistance.AssistanceRecord;
import org.catalyst.model.assistance.AssistanceStatus;
import org.catalyst.model.assistance.ImpactEvaluation;
import org.catalyst.model.beneficiary.Beneficiary;
import org.catalyst.model.communication.BeneficiaryRecipient;
import org.catalyst.model.communication.CommunicationCommand;
import org.catalyst.model.communication.CommunicationCommandInvoker;
import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.communication.NotifyBeneficiaryCommand;
import org.catalyst.model.assistance.MonetaryAssistance;
import org.catalyst.repo.AssistanceRepository.EventAssistanceRow;
import org.catalyst.service.BeneficiaryService;
import org.catalyst.view.SceneManager;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Displays fresh beneficiary details, assistance history, and follow-up notes. */
public final class BeneficiaryDetailsController {
    private static final Logger LOGGER = Logger.getLogger(BeneficiaryDetailsController.class.getName());
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter EVENT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final SceneManager sceneManager;
    private final BeneficiaryService beneficiaryService;
    private int beneficiaryID;
    private Beneficiary beneficiary;

    @FXML private Label officerLabel;
    @FXML private Label nameLabel;
    @FXML private Label contactLabel;
    @FXML private Label householdSizeLabel;
    @FXML private Label needsLabel;
    @FXML private Label messageLabel;
    @FXML private Label historyCountLabel;
    @FXML private Label notesTargetLabel;
    @FXML private Label followUpHintLabel;
    @FXML private Button editButton;
    @FXML private Button recordButton;
    @FXML private Button addNoteButton;
    @FXML private Button approveButton;
    @FXML private Button rejectButton;
    @FXML private Button confirmDeliveryButton;
    @FXML private Button evaluateButton;
    @FXML private Button viewEvaluationsButton;
    @FXML private Button viewEventAssistanceButton;
    @FXML private TableView<AssistanceRecord> historyTable;
    @FXML private TableColumn<AssistanceRecord, LocalDate> dateColumn;
    @FXML private TableColumn<AssistanceRecord, String> statusColumn;
    @FXML private TableColumn<AssistanceRecord, String> eventColumn;
    @FXML private TableColumn<AssistanceRecord, String> typeColumn;
    @FXML private TableColumn<AssistanceRecord, String> categoryColumn;
    @FXML private TableColumn<AssistanceRecord, String> summaryColumn;
    @FXML private TextArea recordNotes;
    @FXML private TextArea followUpField;
    @FXML private DatePicker deliveryDatePicker;
    @FXML private DatePicker evaluationDatePicker;
    @FXML private Spinner<Integer> impactScoreSpinner;
    @FXML private TextField outcomeField;
    @FXML private TextArea evaluationFeedbackField;
    @FXML private CheckBox followUpRequiredCheckBox;
    @FXML private TextArea evaluationHistoryArea;
    @FXML private ComboBox<EventSummary> assistanceEventPicker;
    @FXML private TableView<EventAssistanceRow> eventAssistanceTable;
    @FXML private TableColumn<EventAssistanceRow, Integer> eventAssistanceIdColumn;
    @FXML private TableColumn<EventAssistanceRow, String> eventBeneficiaryColumn;
    @FXML private TableColumn<EventAssistanceRow, LocalDate> eventDeliveryDateColumn;
    @FXML private TableColumn<EventAssistanceRow, String> eventStatusColumn;
    @FXML private TableColumn<EventAssistanceRow, String> eventCategoryColumn;
    @FXML private TableColumn<EventAssistanceRow, String> eventSummaryColumn;
    private Integer evaluationDraftRecordID;

    public BeneficiaryDetailsController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
        this.beneficiaryService = sceneManager.getBeneficiaryService();
    }

    @FXML
    private void initialize() {
        if (!sceneManager.canManageBeneficiaries()) {
            throw new SecurityException("A beneficiary officer account is required.");
        }
        Beneficiary selected = sceneManager.getSelectedBeneficiary();
        if (selected == null || selected.getBeneficiaryID() <= 0) {
            throw new IllegalArgumentException("Select a saved beneficiary.");
        }
        beneficiaryID = selected.getBeneficiaryID();
        officerLabel.setText("Signed in as " + sceneManager.getCurrentUser().getName());

        dateColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().getDate()));
        dateColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty || date == null ? null : DATE_FORMAT.format(date));
            }
        });
        statusColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(
                data.getValue().getStatus().name()));
        eventColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(
                data.getValue().getEventName() == null
                        ? "No linked event"
                        : data.getValue().getEventName()));
        typeColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(
                data.getValue() instanceof MonetaryAssistance ? "Monetary" : "In-kind"));
        categoryColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().getCategory()));
        summaryColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().getSummary()));
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        historyTable.getSelectionModel().selectedItemProperty().addListener((observable, oldRecord, newRecord) ->
                updateSelectedAssistance(newRecord));
        addNoteButton.disableProperty().bind(
                historyTable.getSelectionModel().selectedItemProperty().isNull().or(
                        Bindings.createBooleanBinding(() -> followUpField.getText().isBlank(), followUpField.textProperty())));

        deliveryDatePicker.setValue(LocalDate.now());
        limitCalendarDates(deliveryDatePicker, null);
        evaluationDatePicker.setValue(LocalDate.now());
        impactScoreSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 5, 3));
        configureEventAssistanceTable();
        assistanceEventPicker.setConverter(new StringConverter<>() {
            @Override
            public String toString(EventSummary event) {
                return formatEvent(event);
            }

            @Override
            public EventSummary fromString(String value) {
                return null;
            }
        });
        assistanceEventPicker.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(EventSummary event, boolean empty) {
                super.updateItem(event, empty);
                setText(empty ? null : formatEvent(event));
            }
        });
        viewEventAssistanceButton.disableProperty().bind(
                assistanceEventPicker.valueProperty().isNull());
        deliveryDatePicker.valueProperty().addListener(
                (observable, oldDate, newDate) ->
                        updateActionControls(historyTable.getSelectionModel().getSelectedItem()));

        updateSelectedAssistance(null);
        loadDetails(null, true);
        loadEventsWithAssistance();
    }

    private String formatEvent(EventSummary event) {
        return event == null
                ? ""
                : event.name() + " - " + event.startsAt().format(EVENT_DATE_FORMAT);
    }

    private void configureEventAssistanceTable() {
        eventAssistanceIdColumn.setCellValueFactory(
                data -> new ReadOnlyObjectWrapper<>(data.getValue().assistanceId()));
        eventBeneficiaryColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        data.getValue().beneficiaryReference()
                                + " - " + data.getValue().beneficiaryName()
                                + " (ID " + data.getValue().beneficiaryId() + ")"));
        eventDeliveryDateColumn.setCellValueFactory(
                data -> new ReadOnlyObjectWrapper<>(data.getValue().deliveryDate()));
        eventDeliveryDateColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty || date == null ? "Not delivered" : DATE_FORMAT.format(date));
            }
        });
        eventStatusColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().status().name()));
        eventCategoryColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().category()));
        eventSummaryColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().summary()));
        eventAssistanceTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        eventAssistanceTable.setPlaceholder(
                new Label("Select an event to view its assistance."));
    }

    private void loadEventsWithAssistance() {
        try {
            List<EventSummary> events =
                    beneficiaryService.listEventsWithAssistance(
                            sceneManager.getCurrentUser());
            assistanceEventPicker.getItems().setAll(events);
            if (events.isEmpty()) {
                eventAssistanceTable.setPlaceholder(
                        new Label("No events have linked assistance."));
            }
        } catch (IllegalArgumentException | SecurityException exception) {
            showMessage(exception.getMessage(), true);
            eventAssistanceTable.setPlaceholder(
                    new Label("Linked events are unavailable."));
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not load events with assistance.", exception);
            showMessage("We couldn't load events with assistance.", true);
            eventAssistanceTable.setPlaceholder(
                    new Label("Linked events are unavailable."));
        }
    }

    @FXML
    private void viewAssistanceByEvent() {
        loadAssistanceByEvent(true);
    }

    private void loadAssistanceByEvent(boolean showResultCount) {
        EventSummary selectedEvent = assistanceEventPicker.getValue();
        if (selectedEvent == null) {
            showMessage("Select an event first.", true);
            return;
        }

        try {
            List<EventAssistanceRow> records =
                    beneficiaryService.viewAssistanceByEvent(
                            sceneManager.getCurrentUser(),
                            selectedEvent.eventId()
                    );
            eventAssistanceTable.getItems().setAll(records);
            eventAssistanceTable.setPlaceholder(
                    new Label("No assistance is currently linked to this event."));
            if (!showResultCount) {
                return;
            }
            if (records.isEmpty()) {
                showMessage("No assistance is currently linked to this event.", false);
            } else {
                showMessage(
                        records.size() == 1
                                ? "1 linked assistance record."
                                : records.size() + " linked assistance records.",
                        false
                );
            }
        } catch (IllegalArgumentException | SecurityException exception) {
            eventAssistanceTable.getItems().clear();
            showMessage(exception.getMessage(), true);
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not load assistance for the selected event.", exception);
            showMessage("We couldn't load assistance for this event.", true);
            eventAssistanceTable.getItems().clear();
            eventAssistanceTable.setPlaceholder(
                    new Label("Event assistance is unavailable."));
        }
    }

    @FXML
    private void refresh() {
        AssistanceRecord selected = historyTable.getSelectionModel().getSelectedItem();
        loadDetails(selected == null ? null : selected.getRecordID(), false);
    }

    private boolean loadDetails(Integer selectedRecordID, boolean selectNewest) {
        try {
            Beneficiary fresh = beneficiaryService.getBeneficiaryById(sceneManager.getCurrentUser(), beneficiaryID);
            List<AssistanceRecord> history = beneficiaryService.viewAssistanceHistory(sceneManager.getCurrentUser(), fresh);
            beneficiary = fresh;
            nameLabel.setText(fresh.getName());
            contactLabel.setText(fresh.getContactInfo().isBlank() ? "Not provided" : fresh.getContactInfo());
            householdSizeLabel.setText(Integer.toString(fresh.getHouseholdSize()));
            needsLabel.setText(fresh.getNeeds().isBlank() ? "No needs recorded." : fresh.getNeeds());
            editButton.setDisable(false);
            recordButton.setDisable(false);
            historyTable.getSelectionModel().clearSelection();
            historyTable.getItems().setAll(history);
            historyTable.setPlaceholder(new Label("No assistance recorded yet."));
            historyCountLabel.setText(history.size() == 1 ? "1 record" : history.size() + " records");
            recordNotes.clear();
            showMessage("", false);
            if (selectedRecordID != null) {
                history.stream().filter(record -> record.getRecordID() == selectedRecordID).findFirst()
                        .ifPresent(record -> historyTable.getSelectionModel().select(record));
            } else if (selectNewest && !history.isEmpty()) {
                historyTable.getSelectionModel().selectFirst();
            }
            return true;
        } catch (IllegalArgumentException | SecurityException exception) {
            showUnavailable(exception.getMessage());
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not load beneficiary details or history.", exception);
            showUnavailable("We couldn't load this beneficiary and their history. Please try Refresh.");
        }
        return false;
    }

    private void showUnavailable(String message) {
        beneficiary = null;
        nameLabel.setText("Unavailable");
        contactLabel.setText("-");
        householdSizeLabel.setText("-");
        needsLabel.setText("-");
        editButton.setDisable(true);
        recordButton.setDisable(true);
        followUpField.setDisable(true);
        historyTable.getItems().clear();
        historyTable.setPlaceholder(new Label("History unavailable."));
        historyCountLabel.setText("");
        recordNotes.clear();
        updateSelectedAssistance(null);
        showMessage(message, true);
    }

    private void updateSelectedAssistance(AssistanceRecord selected) {
        limitCalendarDates(evaluationDatePicker, selected == null ? null : selected.getDate());
        if (selected != null && !Integer.valueOf(selected.getRecordID()).equals(evaluationDraftRecordID)) {
            resetEvaluationDraft();
            evaluationDraftRecordID = selected.getRecordID();
        }
        updateNoteSelection(selected);
        updateActionControls(selected);
        loadEvaluationHistory(selected);
    }

    private void limitCalendarDates(DatePicker picker, LocalDate earliestDate) {
        picker.setDayCellFactory(calendar -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setDisable(empty || date == null || date.isAfter(LocalDate.now())
                        || (earliestDate != null && date.isBefore(earliestDate)));
            }
        });
    }

    private void updateActionControls(AssistanceRecord selected) {
        boolean pending = selected != null
                && selected.getStatus() == AssistanceStatus.PENDING;
        boolean approved = selected != null
                && selected.getStatus() == AssistanceStatus.APPROVED;
        boolean evaluable = selected != null
                && (selected.getStatus() == AssistanceStatus.DISTRIBUTED
                || selected.getStatus() == AssistanceStatus.EVALUATED);

        approveButton.setDisable(!pending);
        rejectButton.setDisable(!pending);
        confirmDeliveryButton.setDisable(!approved);
        deliveryDatePicker.setDisable(!approved);
        evaluateButton.setDisable(!evaluable);
        evaluationDatePicker.setDisable(!evaluable);
        impactScoreSpinner.setDisable(!evaluable);
        outcomeField.setDisable(!evaluable);
        evaluationFeedbackField.setDisable(!evaluable);
        followUpRequiredCheckBox.setDisable(!evaluable);
        viewEvaluationsButton.setDisable(selected == null);
    }

    private void loadEvaluationHistory(AssistanceRecord selected) {
        if (selected == null || beneficiary == null) {
            evaluationHistoryArea.clear();
            evaluationHistoryArea.setPromptText(
                    "Select an assistance record to view its evaluations.");
            return;
        }

        try {
            List<ImpactEvaluation> evaluations =
                    beneficiaryService.viewImpactEvaluations(
                            sceneManager.getCurrentUser(),
                            beneficiary,
                            selected.getRecordID()
                    );

            if (evaluations.isEmpty()) {
                evaluationHistoryArea.setText(
                        "No impact evaluations recorded for this assistance.");
                return;
            }

            evaluationHistoryArea.setText(evaluations.stream()
                    .map(this::formatEvaluation)
                    .reduce((first, next) -> first + "\n\n" + next)
                    .orElse(""));
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            evaluationHistoryArea.setText("Evaluation history is unavailable.");
            showMessage(exception.getMessage(), true);
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not load impact evaluation history.", exception);
            evaluationHistoryArea.setText("Evaluation history is unavailable.");
            showMessage("We couldn't load evaluation history. Please try again.", true);
        }
    }

    private String formatEvaluation(ImpactEvaluation evaluation) {
        String feedback = evaluation.feedback().isBlank()
                ? "No feedback"
                : evaluation.feedback();
        return DATE_FORMAT.format(evaluation.evaluationDate())
                + " | Score: " + evaluation.impactScore() + "/5\n"
                + "Outcome: " + evaluation.outcome() + "\n"
                + "Feedback: " + feedback + "\n"
                + "Follow-up required: "
                + (evaluation.followUpRequired() ? "Yes" : "No");
    }

    private void updateNoteSelection(AssistanceRecord selected) {
        boolean hasSelection = selected != null && beneficiary != null;
        followUpField.setDisable(!hasSelection);
        if (hasSelection) {
            recordNotes.setText(selected.getNotes());
            recordNotes.setPromptText("No notes have been recorded for this assistance yet.");
            LocalDate deliveryDate = selected.getDate();
            String delivery = deliveryDate == null ? "No delivery date" : DATE_FORMAT.format(deliveryDate);
            notesTargetLabel.setText("Selected: " + selected.getStatus() + " | " + delivery
                    + " | " + selected.getCategory() + " | " + selected.getSummary());
            followUpHintLabel.setText("Type your new note below, then click Save follow-up note.");
            followUpField.setPromptText("Type a new follow-up note here");
        } else {
            recordNotes.clear();
            recordNotes.setPromptText("Saved notes for the selected assistance record appear here.");
            if (beneficiary == null) {
                notesTargetLabel.setText("Assistance history is unavailable.");
                followUpHintLabel.setText("Refresh the beneficiary details before adding a note.");
            } else if (historyTable.getItems().isEmpty()) {
                notesTargetLabel.setText("No assistance has been recorded for this beneficiary yet.");
                followUpHintLabel.setText("Click Record assistance first. Follow-up notes belong to an assistance record.");
            } else {
                notesTargetLabel.setText("Select an assistance record in the history table above.");
                followUpHintLabel.setText("Select an assistance record above before typing a follow-up note.");
            }
            followUpField.setPromptText("Select an assistance record first");
        }
    }

    @FXML
    private void approveAssistance() {
        runStatusAction(
                "Assistance approved.",
                (selectedBeneficiary, recordID) ->
                        beneficiaryService.approveAssistance(
                                sceneManager.getCurrentUser(),
                                selectedBeneficiary,
                                recordID
                        )
        );
    }

    @FXML
    private void rejectAssistance() {
        runStatusAction(
                "Assistance rejected.",
                (selectedBeneficiary, recordID) ->
                        beneficiaryService.rejectAssistance(
                                sceneManager.getCurrentUser(),
                                selectedBeneficiary,
                                recordID
                        )
        );
    }

    @FXML
    private void confirmDelivery() {
        AssistanceRecord selected = historyTable.getSelectionModel().getSelectedItem();
        if (selected == null || beneficiary == null) {
            showMessage("Select an assistance record first.", true);
            return;
        }
        LocalDate deliveryDate = deliveryDatePicker.getValue();
        if (deliveryDate == null) {
            showMessage("Choose the delivery date.", true);
            return;
        }

        int recordID = selected.getRecordID();
        try {
            beneficiaryService.confirmDelivery(
                    sceneManager.getCurrentUser(),
                    beneficiary,
                    recordID,
                    deliveryDate
            );
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            loadDetails(recordID, false);
            showMessage(exception.getMessage(), true);
            return;
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not confirm assistance delivery.", exception);
            showMessage("We couldn't confirm delivery. Please refresh and try again.", true);
            return;
        }

        // The controller is the Command-pattern Client: notify only after the
        // assistance distribution has been successfully committed.
        try {
            String contact = beneficiary.getContactInfo();
            if (contact != null && contact.trim().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                BeneficiaryRecipient recipient = new BeneficiaryRecipient(
                        beneficiary.getBeneficiaryID(), beneficiary.getName(), contact.trim());
                CommunicationCommand command = new NotifyBeneficiaryCommand(
                        sceneManager.getCommunicationService(), recipient, selected.getCategory(),
                        sceneManager.getCurrentUser().getId());
                CommunicationCommandInvoker invoker = new CommunicationCommandInvoker();
                invoker.setCommand(command);
                DeliveryResult notification = invoker.executeCommand();
                if (notification == null || !notification.isSuccess()) {
                    LOGGER.warning("Assistance was confirmed, but the beneficiary notification failed: "
                            + (notification == null ? "No delivery result." : notification.getErrorMessage()));
                }
            }
        } catch (RuntimeException exception) {
            LOGGER.log(Level.WARNING,
                    "Assistance was confirmed, but the beneficiary notification could not be sent.", exception);
        }

        refreshAfterSave(recordID, "Delivery confirmed.");
    }

    @FXML
    private void evaluateAssistance() {
        AssistanceRecord selected = historyTable.getSelectionModel().getSelectedItem();
        if (selected == null || beneficiary == null) {
            showMessage("Select an assistance record first.", true);
            return;
        }
        if (evaluationDatePicker.getValue() == null) {
            showMessage("Choose the evaluation date.", true);
            return;
        }

        ImpactEvaluation evaluation;
        try {
            evaluation = new ImpactEvaluation(
                    evaluationDatePicker.getValue(),
                    impactScoreSpinner.getValue(),
                    outcomeField.getText(),
                    evaluationFeedbackField.getText(),
                    followUpRequiredCheckBox.isSelected()
            );
        } catch (IllegalArgumentException exception) {
            showMessage(exception.getMessage(), true);
            return;
        }

        int recordID = selected.getRecordID();
        try {
            beneficiaryService.evaluateAssistance(
                    sceneManager.getCurrentUser(),
                    beneficiary,
                    recordID,
                    evaluation
            );
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            loadDetails(recordID, false);
            showMessage(exception.getMessage(), true);
            return;
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not save the impact evaluation.", exception);
            showMessage("We couldn't save the evaluation. Please refresh and try again.", true);
            return;
        }

        resetEvaluationDraft();
        refreshAfterSave(recordID, "Impact evaluation saved.");
    }

    private void resetEvaluationDraft() {
        evaluationDatePicker.setValue(LocalDate.now());
        impactScoreSpinner.getValueFactory().setValue(3);
        outcomeField.clear();
        evaluationFeedbackField.clear();
        followUpRequiredCheckBox.setSelected(false);
    }

    @FXML
    private void viewImpactEvaluations() {
        AssistanceRecord selected = historyTable.getSelectionModel().getSelectedItem();
        if (selected == null || beneficiary == null) {
            showMessage("Select an assistance record first.", true);
            return;
        }
        loadEvaluationHistory(selected);
    }

    private void runStatusAction(
            String successMessage,
            AssistanceAction action) {
        AssistanceRecord selected = historyTable.getSelectionModel().getSelectedItem();
        if (selected == null || beneficiary == null) {
            showMessage("Select an assistance record first.", true);
            return;
        }

        int recordID = selected.getRecordID();
        try {
            action.run(beneficiary, recordID);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            loadDetails(recordID, false);
            showMessage(exception.getMessage(), true);
            return;
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not update assistance status.", exception);
            showMessage("We couldn't update the assistance status. Please refresh and try again.", true);
            return;
        }

        refreshAfterSave(recordID, successMessage);
    }

    private void refreshAfterSave(int recordID, String successMessage) {
        if (loadDetails(recordID, false)) {
            showMessage(successMessage, false);
        } else {
            showMessage("The change was saved, but history could not be reloaded. Please refresh.", true);
        }
        if (assistanceEventPicker.getValue() != null) {
            loadAssistanceByEvent(false);
        }
    }

    @FunctionalInterface
    private interface AssistanceAction {
        void run(Beneficiary beneficiary, int recordID) throws SQLException;
    }

    @FXML
    private void addNote() {
        AssistanceRecord selected = historyTable.getSelectionModel().getSelectedItem();
        if (selected == null || beneficiary == null) {
            showMessage("Select an assistance record first.", true);
            return;
        }
        try {
            beneficiaryService.addNote(sceneManager.getCurrentUser(), selected, followUpField.getText());
        } catch (IllegalArgumentException | SecurityException exception) {
            showMessage(exception.getMessage(), true);
            return;
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not add the follow-up note.", exception);
            showMessage("We couldn't save the note. Your text is still available to retry.", true);
            return;
        }

        followUpField.clear();
        if (loadDetails(selected.getRecordID(), false)) {
            showMessage("Follow-up note added.", false);
        } else {
            showMessage("The note was saved, but history could not be reloaded. Please try Refresh.", true);
        }
    }

    @FXML
    private void editBeneficiary() {
        if (beneficiary == null) {
            return;
        }
        try {
            sceneManager.showEditBeneficiaryFromDetails(beneficiary);
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            LOGGER.log(Level.SEVERE, "Could not open the beneficiary editor.", exception);
            showMessage("We couldn't open the beneficiary editor.", true);
        }
    }

    @FXML
    private void recordAssistance() {
        if (beneficiary == null) {
            return;
        }
        try {
            sceneManager.showRecordAssistance(beneficiary);
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            LOGGER.log(Level.SEVERE, "Could not open the assistance form.", exception);
            showMessage("We couldn't open the assistance form.", true);
        }
    }

    @FXML
    private void backToList() {
        try {
            sceneManager.showBeneficiaryList();
        } catch (IOException | SecurityException exception) {
            LOGGER.log(Level.SEVERE, "Could not open the beneficiary list.", exception);
            showMessage("We couldn't open the beneficiary list.", true);
        }
    }

    private void showMessage(String message, boolean error) {
        messageLabel.getStyleClass().remove("error-message");
        if (error) {
            messageLabel.getStyleClass().add("error-message");
        }
        messageLabel.setText(message);
    }
}
