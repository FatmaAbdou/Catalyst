package org.catalyst.controller;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import org.catalyst.model.Event.*;
import org.catalyst.model.user.User;
import org.catalyst.service.EventService;
import org.catalyst.view.SceneManager;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Time;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class EventOrganizerController {
    private static final Logger LOG = Logger.getLogger(EventOrganizerController.class.getName());
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
    private final SceneManager sceneManager;
    private final EventService service;
    private final User actor;
    private List<ManagedEvent> events = List.of();
    private List<EventParticipant> participants = List.of();
    private ManagedEvent editing;
    private boolean busy;
    private boolean loadingChoices;
    private record ScreenData(List<ManagedEvent> events, List<EventCampaign> campaigns) {}
    @FunctionalInterface private interface DatabaseAction<T> { T run() throws Exception; }

    @FXML private TabPane organizerTabs;
    @FXML private Tab eventsTab;
    @FXML private Tab eventFormTab;
    @FXML private Tab participantsTab;
    @FXML private Label messageLabel;
    @FXML private Label formTitleLabel;
    @FXML private Button homeButton;
    @FXML private Button logoutButton;
    @FXML private Button refreshEventsButton;
    @FXML private Button newEventButton;
    @FXML private Button editEventButton;
    @FXML private Button viewParticipantsButton;
    @FXML private Button completeEventButton;
    @FXML private Button cancelEventButton;
    @FXML private Button saveEventButton;
    @FXML private Button discardChangesButton;
    @FXML private TextField eventSearchField;
    @FXML private ComboBox<String> statusFilterBox;
    @FXML private TableView<ManagedEvent> eventsTable;
    @FXML private TableColumn<ManagedEvent, String> eventNameColumn;
    @FXML private TableColumn<ManagedEvent, String> eventTypeColumn;
    @FXML private TableColumn<ManagedEvent, String> eventStartColumn;
    @FXML private TableColumn<ManagedEvent, String> eventLocationColumn;
    @FXML private TableColumn<ManagedEvent, String> eventStatusColumn;
    @FXML private TableColumn<ManagedEvent, String> eventPlacesColumn;
    @FXML private TableColumn<ManagedEvent, String> eventPriceColumn;
    @FXML private ComboBox<String> eventTypeBox;
    @FXML private TextField eventNameField;
    @FXML private TextArea descriptionField;
    @FXML private TextField locationField;
    @FXML private DatePicker eventDatePicker;
    @FXML private TextField startTimeField;
    @FXML private TextField endTimeField;
    @FXML private TextField capacityField;
    @FXML private TextField ticketPriceField;
    @FXML private ComboBox<EventCampaign> campaignBox;
    @FXML private VBox workshopFieldsBox;
    @FXML private VBox fundraiserFieldsBox;
    @FXML private TextField instructorField;
    @FXML private TextField topicField;
    @FXML private TextArea prerequisiteSkillsField;
    @FXML private TextField fundraisingGoalField;
    @FXML private ComboBox<ManagedEvent> participantEventBox;
    @FXML private TableView<EventParticipant> participantsTable;
    @FXML private TableColumn<EventParticipant, String> participantNameColumn;
    @FXML private TableColumn<EventParticipant, String> participantEmailColumn;
    @FXML private TableColumn<EventParticipant, String> registrationStatusColumn;
    @FXML private TableColumn<EventParticipant, String> ticketReferenceColumn;
    @FXML private TableColumn<EventParticipant, String> attendanceColumn;
    @FXML private Button markAttendedButton;
    @FXML private ComboBox<EventNoticeType> noticeTypeBox;
    @FXML private Label recipientSummaryLabel;
    @FXML private TextField noticeSubjectField;
    @FXML private TextArea noticeBodyField;
    @FXML private Button sendNoticeButton;

    public EventOrganizerController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
        this.service = sceneManager.getEventService();
        this.actor = sceneManager.getCurrentUser();
    }

    @FXML
    private void initialize() {
        requireSession();
        eventTypeBox.getItems().setAll("Workshop", "Fundraiser");
        eventTypeBox.valueProperty().addListener((observable, before, value) -> {
            showSection(workshopFieldsBox, "Workshop".equals(value));
            showSection(fundraiserFieldsBox, "Fundraiser".equals(value));
        });
        statusFilterBox.getItems().setAll("All statuses", "UPCOMING", "COMPLETED", "CANCELLED");
        statusFilterBox.setValue("All statuses");
        statusFilterBox.valueProperty().addListener((observable, before, value) -> filterEvents());
        eventSearchField.textProperty().addListener((observable, before, value) -> filterEvents());
        eventNameColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().details().name()));
        eventTypeColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(typeLabel(row.getValue().type())));
        eventStartColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(DATE.format(
                new Date(row.getValue().details().date().getTime()).toLocalDate()
                        .atTime(row.getValue().details().startTime().toLocalTime()))));
        eventLocationColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().details().location()));
        eventStatusColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().status().name()));
        eventPlacesColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().reservedSeats() + " / " + row.getValue().details().capacity()));
        eventPriceColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(money(row.getValue().details().ticketPrice())));
        participantNameColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().name()));
        participantEmailColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().email()));
        registrationStatusColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().status()));
        ticketReferenceColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(text(row.getValue().ticketReference())));
        attendanceColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().attended() ? "Attended" : "Not recorded"));
        eventsTable.getSelectionModel().selectedItemProperty().addListener((observable, before, value) -> updateButtons());
        participantsTable.getSelectionModel().selectedItemProperty().addListener((observable, before, value) -> updateButtons());
        participantEventBox.valueProperty().addListener((observable, before, value) -> {
            if (loadingChoices) return;
            noticeSubjectField.clear(); noticeBodyField.clear();
            noticeTypeBox.setValue(value != null && value.status() == EventStatus.CANCELLED
                    ? EventNoticeType.CANCELLATION : EventNoticeType.REMINDER);
            loadParticipants(null);
        });
        noticeTypeBox.getItems().setAll(EventNoticeType.values());
        noticeTypeBox.valueProperty().addListener((observable, before, value) -> {
            ManagedEvent event = participantEventBox.getValue();
            if (event != null && value != null) noticeSubjectField.setText(value + ": " + event.details().name());
            updateButtons();
        });
        noticeSubjectField.textProperty().addListener((observable, before, value) -> updateButtons());
        noticeBodyField.textProperty().addListener((observable, before, value) -> updateButtons());
        homeButton.setOnAction(action -> goHome());
        logoutButton.setOnAction(action -> { sceneManager.setCurrentUser(null); goHome(); });
        refreshEventsButton.setOnAction(action -> loadData(null));
        newEventButton.setOnAction(action -> { clearForm(); organizerTabs.getSelectionModel().select(eventFormTab); });
        discardChangesButton.setOnAction(action -> { clearForm(); organizerTabs.getSelectionModel().select(eventsTab); });
        saveEventButton.setOnAction(action -> saveEvent());
        editEventButton.setOnAction(action -> editSelected());
        viewParticipantsButton.setOnAction(action -> viewParticipants());
        completeEventButton.setOnAction(action -> changeStatus(EventStatus.COMPLETED));
        cancelEventButton.setOnAction(action -> changeStatus(EventStatus.CANCELLED));
        markAttendedButton.setOnAction(action -> markAttended());
        sendNoticeButton.setOnAction(action -> sendNotice());
        clearForm();
        loadData(null);
    }

    private void loadData(String successMessage) {
        Integer previousEvent = participantEventBox.getValue() == null ? null : participantEventBox.getValue().id();
        Integer previousCampaign = campaignBox.getValue() == null ? null : campaignBox.getValue().id();
        runAsync(() -> new ScreenData(service.listEvents(actor), service.listCampaigns(actor)), data -> {
            events = data.events();
            campaignBox.getItems().setAll(data.campaigns());
            campaignBox.setValue(data.campaigns().stream().filter(c -> Objects.equals(c.id(), previousCampaign)).findFirst()
                    .orElse(data.campaigns().getFirst()));
            filterEvents();
            loadingChoices = true;
            participantEventBox.getItems().setAll(events);
            participantEventBox.setValue(events.stream().filter(e -> Objects.equals(e.id(), previousEvent)).findFirst().orElse(null));
            loadingChoices = false;
            if (participantEventBox.getValue() != null) loadParticipants(successMessage);
            else {
                participants = List.of(); participantsTable.getItems().clear();
                showMessage(successMessage == null ? "Events loaded. Select an event to manage it." : successMessage, false);
                updateButtons();
            }
        }, successMessage == null ? "Could not load events. Refresh to try again."
                : successMessage + " The list could not refresh; avoid resubmitting the operation.");
    }

    private void filterEvents() {
        String query = eventSearchField.getText().trim().toLowerCase(Locale.ROOT);
        String status = statusFilterBox.getValue();
        eventsTable.getItems().setAll(events.stream()
                .filter(e -> e.details().name().toLowerCase(Locale.ROOT).contains(query))
                .filter(e -> status == null || status.equals("All statuses") || e.status().name().equals(status)).toList());
        updateButtons();
    }

    private void editSelected() {
        ManagedEvent event = eventsTable.getSelectionModel().getSelectedItem();
        if (event == null || event.status() != EventStatus.UPCOMING) return;
        clearForm(); editing = event;
        EventDetails details = event.details();
        if (event.type().equals("GENERAL")) eventTypeBox.getItems().add("General");
        eventTypeBox.setValue(typeLabel(event.type())); eventTypeBox.setDisable(true);
        eventNameField.setText(details.name()); descriptionField.setText(text(details.description()));
        locationField.setText(details.location()); eventDatePicker.setValue(new Date(details.date().getTime()).toLocalDate());
        startTimeField.setText(TIME.format(details.startTime().toLocalTime())); endTimeField.setText(TIME.format(details.endTime().toLocalTime()));
        capacityField.setText(Integer.toString(details.capacity())); ticketPriceField.setText(money(details.ticketPrice()));
        instructorField.setText(text(details.instructor())); topicField.setText(text(details.topic()));
        prerequisiteSkillsField.setText(text(details.prerequisiteSkills())); fundraisingGoalField.setText(money(details.fundraisingGoal()));
        campaignBox.setValue(campaignBox.getItems().stream().filter(c -> Objects.equals(c.id(), event.campaignId())).findFirst().orElse(null));
        formTitleLabel.setText("Edit " + details.name()); saveEventButton.setText("Save changes");
        organizerTabs.getSelectionModel().select(eventFormTab);
    }

    private void saveEvent() {
        requireSession();
        EventDetails details;
        try { details = readDetails(); }
        catch (IllegalArgumentException exception) { showMessage(exception.getMessage(), true); return; }
        Integer campaign = campaignBox.getValue() == null ? null : campaignBox.getValue().id();
        ManagedEvent current = editing;
        EventFactory factory = current == null ? switch (eventTypeBox.getValue()) {
            case "Workshop" -> new WorkshopCreator();
            case "Fundraiser" -> new FundraiserCreator();
            default -> throw new IllegalArgumentException("Choose an event type.");
        } : null;
        runAsync(() -> {
            if (current == null) {
                int createdId = service.createEvent(actor, factory, details, campaign);
                return createdId;
            }
            service.editEvent(actor, current.id(), details, campaign);
            return current.id();
        }, id -> {
            clearForm(); organizerTabs.getSelectionModel().select(eventsTab);
            loadData("Event " + id + " saved successfully.");
        });
    }

    private EventDetails readDetails() {
        String type = eventTypeBox.getValue();
        if (type == null) throw new IllegalArgumentException("Choose an event type.");
        if (eventDatePicker.getValue() == null) throw new IllegalArgumentException("Choose an event date.");
        LocalTime start;
        LocalTime end;
        int capacity;
        try {
            start = LocalTime.parse(startTimeField.getText().trim(), TIME);
            end = LocalTime.parse(endTimeField.getText().trim(), TIME);
        } catch (DateTimeParseException exception) { throw new IllegalArgumentException("Enter times as HH:mm, for example 09:00."); }
        try { capacity = Integer.parseInt(capacityField.getText().trim()); }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("Capacity must be a whole number."); }
        return new EventDetails(eventNameField.getText().trim(), descriptionField.getText().trim(), locationField.getText().trim(),
                Date.valueOf(eventDatePicker.getValue()), Time.valueOf(start), Time.valueOf(end), capacity,
                parseMoney(ticketPriceField.getText(), "Ticket price"),
                type.equals("Workshop") ? instructorField.getText().trim() : "",
                type.equals("Workshop") ? topicField.getText().trim() : "",
                type.equals("Workshop") ? prerequisiteSkillsField.getText().trim() : "",
                type.equals("Fundraiser") ? parseMoney(fundraisingGoalField.getText(), "Fundraising goal") : 0f);
    }

    private float parseMoney(String input, String label) {
        try {
            BigDecimal amount = new BigDecimal(input.isBlank() ? "0" : input.trim()).setScale(2, java.math.RoundingMode.UNNECESSARY);
            float value = amount.floatValue();
            if (!Float.isFinite(value) || amount.signum() < 0 || amount.precision() > 12
                    || new BigDecimal(Float.toString(value)).compareTo(amount) != 0) {
                throw new IllegalArgumentException(label + " is outside the supported amount range.");
            }
            return value;
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new IllegalArgumentException(label + " must be an amount with at most two decimal places.");
        }
    }

    private void changeStatus(EventStatus status) {
        ManagedEvent event = eventsTable.getSelectionModel().getSelectedItem();
        if (event == null) return;
        String warning = status == EventStatus.CANCELLED
                ? "Active registrations and tickets will be cancelled. Recorded payments require refund review. Notices are sent separately."
                : "Pending registrations will be cancelled. Confirmed participants remain available for attendance records.";
        if (!confirm("Mark " + event.details().name() + " as " + status + "?\n" + warning)) return;
        runAsync(() -> { service.setStatus(actor, event.id(), status); return event.id(); }, id -> {
            if (editing != null && editing.id() == id) clearForm();
            loadData("Event " + id + " marked " + status + ".");
        });
    }

    private void viewParticipants() {
        ManagedEvent event = eventsTable.getSelectionModel().getSelectedItem();
        if (event == null) return;
        organizerTabs.getSelectionModel().select(participantsTab);
        if (Objects.equals(participantEventBox.getValue(), event)) loadParticipants(null);
        else participantEventBox.setValue(event);
    }

    private void loadParticipants(String successMessage) {
        ManagedEvent event = participantEventBox.getValue();
        if (event == null) { participants = List.of(); participantsTable.getItems().clear(); updateButtons(); return; }
        runAsync(() -> service.participants(actor, event.id()), rows -> {
            participants = rows; participantsTable.getItems().setAll(rows); updateButtons();
            showMessage(successMessage == null ? rows.size() + " registration records loaded." : successMessage, false);
        }, successMessage == null ? "Could not load participants. Refresh to try again."
                : successMessage + " The participant list could not refresh.");
    }

    private void markAttended() {
        ManagedEvent event = participantEventBox.getValue();
        EventParticipant participant = participantsTable.getSelectionModel().getSelectedItem();
        if (event == null || participant == null) return;
        runAsync(() -> { service.markAttended(actor, event.id(), participant.registrationId()); return participant.name(); },
                name -> loadParticipants("Attendance recorded for " + name + "."));
    }

    private void sendNotice() {
        ManagedEvent event = participantEventBox.getValue();
        EventNoticeType type = noticeTypeBox.getValue();
        if (event == null || type == null) return;
        long count = participants.stream().filter(type::includes).count();
        if (!confirm("Send " + type + " for " + event.details().name() + " to " + count + " participants?\nDelivery uses the configured simulated channels.")) return;
        String subject = noticeSubjectField.getText(); String body = noticeBodyField.getText();
        runAsync(() -> service.sendNotice(actor, event.id(), type, subject, body), result -> {
            showMessage("Notices recorded: " + result.simulated() + " simulated successfully, " + result.failed() + " failed.", result.failed() > 0);
        });
    }

    private void updateButtons() {
        ManagedEvent selected = eventsTable.getSelectionModel().getSelectedItem();
        boolean upcoming = selected != null && selected.status() == EventStatus.UPCOMING;
        editEventButton.setDisable(busy || !upcoming); completeEventButton.setDisable(busy || !upcoming);
        cancelEventButton.setDisable(busy || !upcoming); viewParticipantsButton.setDisable(busy || selected == null);
        ManagedEvent event = participantEventBox.getValue();
        EventParticipant participant = participantsTable.getSelectionModel().getSelectedItem();
        markAttendedButton.setDisable(busy || event == null || event.status() == EventStatus.CANCELLED
                || participant == null || !participant.status().equals("CONFIRMED") || participant.attended());
        EventNoticeType type = noticeTypeBox.getValue();
        long count = type == null ? 0 : participants.stream().filter(type::includes).count();
        recipientSummaryLabel.setText(count + " matching participants. Delivery results are recorded in the database.");
        boolean allowed = event != null && type != null && switch (type) {
            case REMINDER -> event.status() == EventStatus.UPCOMING;
            case UPDATE -> event.status() != EventStatus.CANCELLED;
            case CANCELLATION -> event.status() == EventStatus.CANCELLED;
        };
        sendNoticeButton.setDisable(busy || !allowed || count == 0 || noticeSubjectField.getText().isBlank()
                || noticeBodyField.getText().isBlank());
    }

    private void clearForm() {
        editing = null;
        eventTypeBox.setDisable(false); eventTypeBox.getItems().setAll("Workshop", "Fundraiser"); eventTypeBox.setValue(null);
        eventNameField.clear(); descriptionField.clear(); locationField.clear(); eventDatePicker.setValue(null);
        startTimeField.clear(); endTimeField.clear(); capacityField.clear(); ticketPriceField.setText("0.00");
        instructorField.clear(); topicField.clear(); prerequisiteSkillsField.clear(); fundraisingGoalField.setText("0.00");
        if (!campaignBox.getItems().isEmpty()) campaignBox.getSelectionModel().selectFirst();
        formTitleLabel.setText("Create an event"); saveEventButton.setText("Save event  →");
    }

    private <T> void runAsync(DatabaseAction<T> action, Consumer<T> onSuccess) {
        runAsync(action, onSuccess, null);
    }

    private <T> void runAsync(DatabaseAction<T> action, Consumer<T> onSuccess, String failureMessage) {
        requireSession();
        if (busy) return;
        busy = true; organizerTabs.setDisable(true); refreshEventsButton.setDisable(true);
        showMessage("Working…", false);
        Task<T> task = new Task<>() { @Override protected T call() throws Exception { return action.run(); } };
        task.setOnSucceeded(event -> {
            finishTask();
            if (sceneManager.getCurrentUser() == actor) onSuccess.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            finishTask();
            Throwable error = task.getException(); LOG.log(Level.WARNING, "Organizer operation failed.", error);
            if (sceneManager.getCurrentUser() != actor) return;
            showMessage(failureMessage != null ? failureMessage : error instanceof SQLException
                    ? "Could not confirm the operation. Refresh before retrying; check the console for details."
                    : error.getMessage(), true);
        });
        Thread worker = new Thread(task, "event-organizer-ui"); worker.setDaemon(true); worker.start();
    }

    private void finishTask() { busy = false; organizerTabs.setDisable(false); refreshEventsButton.setDisable(false); updateButtons(); }
    private void requireSession() {
        if (sceneManager.getCurrentUser() != actor || !sceneManager.canManageEvents()) throw new SecurityException("Sign in as an event organizer.");
    }
    private boolean confirm(String text) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        alert.initOwner(sceneManager.getStage()); return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }
    private void goHome() {
        try { sceneManager.showWelcome(); }
        catch (IOException exception) { LOG.log(Level.WARNING, "Could not open Home.", exception); showMessage("Could not open Home.", true); }
    }
    private void showMessage(String message, boolean error) {
        messageLabel.getStyleClass().remove("error-message");
        if (error) messageLabel.getStyleClass().add("error-message");
        messageLabel.setText(message == null ? "Operation failed." : message);
    }
    private void showSection(VBox box, boolean visible) { box.setVisible(visible); box.setManaged(visible); }
    private String money(float value) { return new BigDecimal(Float.toString(value)).setScale(2).toPlainString(); }
    private String text(String value) { return value == null ? "" : value; }
    private String typeLabel(String type) { return switch (type) { case "WORKSHOP" -> "Workshop"; case "FUNDRAISER" -> "Fundraiser"; default -> "General"; }; }
}
