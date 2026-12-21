package org.catalyst.controller;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import org.catalyst.model.Event.*;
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
import java.util.logging.Level;
import java.util.logging.Logger;

/** Organizer screen wired to the currently implemented event service operations. */
public final class EventOrganizerController {
    private static final Logger LOG = Logger.getLogger(EventOrganizerController.class.getName());
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withResolverStyle(ResolverStyle.STRICT);
    private final SceneManager sceneManager;
    private final EventService eventService;
    private List<EventSummary> upcomingEvents = List.of();
    private boolean saving;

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
    @FXML private TableView<EventSummary> eventsTable;
    @FXML private TableColumn<EventSummary, String> eventNameColumn;
    @FXML private TableColumn<EventSummary, String> eventTypeColumn;
    @FXML private TableColumn<EventSummary, String> eventStartColumn;
    @FXML private TableColumn<EventSummary, String> eventLocationColumn;
    @FXML private TableColumn<EventSummary, String> eventStatusColumn;
    @FXML private TableColumn<EventSummary, String> eventPlacesColumn;
    @FXML private TableColumn<EventSummary, String> eventPriceColumn;
    @FXML private ComboBox<String> eventTypeBox;
    @FXML private TextField eventNameField;
    @FXML private TextArea descriptionField;
    @FXML private TextField locationField;
    @FXML private DatePicker eventDatePicker;
    @FXML private TextField startTimeField;
    @FXML private TextField endTimeField;
    @FXML private TextField capacityField;
    @FXML private TextField ticketPriceField;
    @FXML private ComboBox<String> campaignBox;
    @FXML private VBox workshopFieldsBox;
    @FXML private VBox fundraiserFieldsBox;

    public EventOrganizerController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
        this.eventService = sceneManager.getEventService();
    }

    @FXML
    private void initialize() {
        requireOrganizer();
        eventTypeBox.getItems().setAll("Workshop", "Fundraiser");
        eventTypeBox.valueProperty().addListener((observable, oldValue, value) -> {
            showSection(workshopFieldsBox, "Workshop".equals(value));
            showSection(fundraiserFieldsBox, "Fundraiser".equals(value));
        });
        // These fields have no database storage yet, so prevent unsaved input.
        workshopFieldsBox.setDisable(true);
        fundraiserFieldsBox.setDisable(true);
        Tooltip.install(workshopFieldsBox, new Tooltip("Workshop-specific storage is not implemented yet."));
        Tooltip.install(fundraiserFieldsBox, new Tooltip("Fundraising-goal storage is not implemented yet."));
        campaignBox.setDisable(true);
        campaignBox.setPromptText("Campaign linking is not implemented yet");
        participantsTab.setDisable(true);
        disablePendingAction(editEventButton, "Loading full event details is not implemented yet.");
        disablePendingAction(viewParticipantsButton, "Participant listing is not implemented yet.");
        disablePendingAction(completeEventButton, "Event status updates are not implemented yet.");
        disablePendingAction(cancelEventButton, "Event cancellation is not implemented yet.");
        statusFilterBox.getItems().setAll("Upcoming");
        statusFilterBox.setValue("Upcoming");
        statusFilterBox.setDisable(true);
        eventTypeColumn.setVisible(false);
        eventPlacesColumn.setVisible(false);
        eventNameColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().name()));
        eventLocationColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().location()));
        eventStartColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(
                row.getValue().startsAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"))));
        eventStatusColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>("Upcoming"));
        eventPriceColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(
                row.getValue().ticketPrice().signum() == 0 ? "Free" : row.getValue().ticketPrice().toPlainString()));
        eventSearchField.textProperty().addListener((observable, oldValue, value) -> filterEvents());
        homeButton.setOnAction(action -> navigateHome());
        logoutButton.setOnAction(action -> {
            sceneManager.setCurrentUser(null);
            navigateHome();
        });
        refreshEventsButton.setOnAction(action -> refreshEvents());
        newEventButton.setOnAction(action -> {
            clearForm();
            organizerTabs.getSelectionModel().select(eventFormTab);
        });
        discardChangesButton.setOnAction(action -> {
            clearForm();
            organizerTabs.getSelectionModel().select(eventsTab);
        });
        saveEventButton.setOnAction(action -> saveEvent());
        formTitleLabel.setText("Create an event");
        eventFormTab.setText("Create event");
        refreshEvents();
    }

    private void saveEvent() {
        if (saving) return;
        requireOrganizer();
        saving = true;
        saveEventButton.setDisable(true);
        int eventId;
        try {
            EventDetails details = readDetails();
            EventFactory factory = switch (eventTypeBox.getValue()) {
                case "Workshop" -> new WorkshopCreator();
                case "Fundraiser" -> new FundraiserCreator();
                default -> throw new IllegalArgumentException("Choose an event type.");
            };
            eventId = eventService.createEvent(factory, details);
        } catch (IllegalArgumentException exception) {
            showMessage(exception.getMessage(), true);
            return;
        } catch (SQLException exception) {
            LOG.log(Level.SEVERE, "Could not create the event.", exception);
            showMessage("The save could not be confirmed. Refresh the list before trying again.", true);
            return;
        } finally {
            saving = false;
            saveEventButton.setDisable(false);
        }
        clearForm();
        organizerTabs.getSelectionModel().select(eventsTab);
        if (refreshEvents()) {
            showMessage("Event " + eventId + " created successfully.", false);
        } else {
            showMessage("Event " + eventId + " was created, but the list could not refresh. Do not resubmit it.", true);
        }
    }

    private EventDetails readDetails() {
        if (eventTypeBox.getValue() == null) throw new IllegalArgumentException("Choose an event type.");
        String name = eventNameField.getText().trim();
        String location = locationField.getText().trim();
        if (name.isEmpty() || location.isEmpty()) throw new IllegalArgumentException("Enter an event name and location.");
        if (name.length() > 200 || location.length() > 255) throw new IllegalArgumentException("Name must be at most 200 characters and location at most 255.");
        if (eventDatePicker.getValue() == null) throw new IllegalArgumentException("Choose an event date.");
        LocalTime start;
        LocalTime end;
        try {
            start = LocalTime.parse(startTimeField.getText().trim(), TIME);
            end = LocalTime.parse(endTimeField.getText().trim(), TIME);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Enter times as HH:mm, for example 09:00.");
        }
        if (!end.isAfter(start)) throw new IllegalArgumentException("End time must be after start time on the same day.");
        int capacity;
        BigDecimal price;
        try {
            capacity = Integer.parseInt(capacityField.getText().trim());
            price = new BigDecimal(ticketPriceField.getText().trim()).setScale(2, java.math.RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new IllegalArgumentException("Enter a whole-number capacity and a price with at most two decimal places.");
        }
        if (capacity <= 0) throw new IllegalArgumentException("Capacity must be greater than zero.");
        if (price.signum() < 0 || price.precision() > 12) throw new IllegalArgumentException("Price must be between 0 and 9999999999.99.");
        // Match the existing EventDetails model, which stores monetary fields as float.
        float storedPrice = price.floatValue();
        if (new BigDecimal(Float.toString(storedPrice)).compareTo(price) != 0) {
            throw new IllegalArgumentException("This price cannot be stored accurately by the current event model.");
        }
        return new EventDetails(name, descriptionField.getText().trim(), location,
                Date.valueOf(eventDatePicker.getValue()), Time.valueOf(start), Time.valueOf(end),
                capacity, storedPrice, "", "", "", 0f);
    }

    private boolean refreshEvents() {
        requireOrganizer();
        try {
            upcomingEvents = eventService.listUpcomingEvents();
            filterEvents();
            showMessage("Showing upcoming events. Type-specific details are not yet stored.", false);
            return true;
        } catch (SQLException exception) {
            LOG.log(Level.SEVERE, "Could not load upcoming events.", exception);
            showMessage("Could not refresh events. The displayed list may be out of date.", true);
            return false;
        }
    }

    private void filterEvents() {
        String query = eventSearchField.getText().trim().toLowerCase(Locale.ROOT);
        eventsTable.getItems().setAll(upcomingEvents.stream()
                .filter(event -> event.name().toLowerCase(Locale.ROOT).contains(query)).toList());
    }

    private void clearForm() {
        eventNameField.clear();
        descriptionField.clear();
        locationField.clear();
        eventDatePicker.setValue(null);
        startTimeField.clear();
        endTimeField.clear();
        capacityField.clear();
        ticketPriceField.setText("0.00");
        eventTypeBox.setValue(null);
    }

    private void requireOrganizer() {
        if (!sceneManager.canManageEvents()) throw new SecurityException("Sign in with an event organizer account.");
    }

    private void navigateHome() {
        try {
            sceneManager.showWelcome();
        } catch (IOException exception) {
            LOG.log(Level.SEVERE, "Could not open the home screen.", exception);
            showMessage("Could not open Home. Please try again.", true);
        }
    }

    private void showMessage(String message, boolean error) {
        messageLabel.getStyleClass().remove("error-message");
        if (error) messageLabel.getStyleClass().add("error-message");
        messageLabel.setText(message);
    }

    private void showSection(VBox section, boolean visible) {
        section.setVisible(visible);
        section.setManaged(visible);
    }

    private void disablePendingAction(Button button, String explanation) {
        button.setDisable(true);
        button.setTooltip(new Tooltip(explanation));
    }
}
