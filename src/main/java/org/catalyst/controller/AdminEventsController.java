package org.catalyst.controller;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.catalyst.model.Event.EventCampaign;
import org.catalyst.model.Event.EventDetails;
import org.catalyst.model.Event.EventStatus;
import org.catalyst.model.Event.ManagedEvent;
import org.catalyst.service.AdminOperations;
import org.catalyst.view.SceneManager;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Time;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class AdminEventsController {
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter START =
            DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");

    private final AdminOperations operations;
    private final ObservableList<ManagedEvent> events = FXCollections.observableArrayList();
    private final FilteredList<ManagedEvent> filtered = new FilteredList<>(events);

    @FXML private TableView<ManagedEvent> table;
    @FXML private TableColumn<ManagedEvent, String> nameColumn;
    @FXML private TableColumn<ManagedEvent, String> typeColumn;
    @FXML private TableColumn<ManagedEvent, String> startColumn;
    @FXML private TableColumn<ManagedEvent, String> locationColumn;
    @FXML private TableColumn<ManagedEvent, String> statusColumn;
    @FXML private TableColumn<ManagedEvent, String> capacityColumn;
    @FXML private TableColumn<ManagedEvent, String> priceColumn;
    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private Label editorTitle;
    @FXML private ComboBox<String> typeField;
    @FXML private TextField nameField;
    @FXML private TextArea descriptionField;
    @FXML private TextField locationField;
    @FXML private DatePicker dateField;
    @FXML private TextField startTimeField;
    @FXML private TextField endTimeField;
    @FXML private TextField capacityField;
    @FXML private TextField ticketPriceField;
    @FXML private ComboBox<EventCampaign> campaignField;
    @FXML private VBox workshopFields;
    @FXML private TextField instructorField;
    @FXML private TextField topicField;
    @FXML private TextArea prerequisiteSkillsField;
    @FXML private VBox fundraiserFields;
    @FXML private TextField fundraisingGoalField;
    @FXML private Button saveButton;
    @FXML private Button completeEventButton;
    @FXML private Button cancelEventButton;
    @FXML private Label message;

    public AdminEventsController(SceneManager sceneManager) {
        operations = sceneManager.getAdminOperations();
    }

    @FXML
    private void initialize() {
        AdminView.configureTable(table, "No matching events.");
        AdminView.column(nameColumn, event -> event.details().name());
        AdminView.column(typeColumn, event -> typeLabel(event.type()));
        AdminView.column(startColumn, event -> START.format(new Date(event.details().date().getTime())
                .toLocalDate().atTime(event.details().startTime().toLocalTime())));
        AdminView.column(locationColumn, event -> event.details().location());
        AdminView.column(statusColumn, event -> event.status().name());
        AdminView.column(capacityColumn, event -> event.reservedSeats() + " / " + event.details().capacity());
        AdminView.column(priceColumn, event -> money(event.details().ticketPrice()));
        AdminView.setTableItems(table, filtered);
        table.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> showEditor(selected));

        statusFilter.getItems().setAll("All statuses");
        statusFilter.getItems().addAll(Arrays.stream(EventStatus.values()).map(Enum::name).toList());
        statusFilter.getSelectionModel().selectFirst();
        statusFilter.valueProperty().addListener((observable, previous, value) -> applyFilter());
        searchField.textProperty().addListener((observable, previous, value) -> applyFilter());
        typeField.getItems().setAll("Workshop", "Fundraiser");
        typeField.valueProperty().addListener((observable, previous, value) -> {
            showSection(workshopFields, "Workshop".equals(value));
            showSection(fundraiserFields, "Fundraiser".equals(value));
        });
        showEditor(null);
    }

    @FXML
    void refresh() {
        AdminView.run(message, this::loadEvents);
    }

    @FXML
    private void newEvent() {
        table.getSelectionModel().clearSelection();
        showEditor(null);
        AdminView.feedback(message, "", false);
        nameField.requestFocus();
    }

    @FXML
    private void save() {
        AdminView.run(message, () -> {
            ManagedEvent selected = table.getSelectionModel().getSelectedItem();
            EventDetails details = readDetails();
            EventCampaign campaign = campaignField.getValue();
            if (selected == null) {
                operations.createEvent(details, typeField.getValue(), campaign == null ? null : campaign.id());
            } else {
                operations.updateEvent(selected.id(), details, campaign == null ? null : campaign.id());
            }
            loadEvents();
            AdminView.feedback(message, selected == null ? "Event created." : "Event updated.", false);
        });
    }

    @FXML
    private void cancelEvent() {
        changeStatus(EventStatus.CANCELLED);
    }

    @FXML
    private void completeEvent() {
        changeStatus(EventStatus.COMPLETED);
    }

    private void changeStatus(EventStatus status) {
        ManagedEvent selected = table.getSelectionModel().getSelectedItem();
        if (selected == null || selected.status() != EventStatus.UPCOMING) return;
        String warning = status == EventStatus.CANCELLED
                ? "Active registrations and tickets will be cancelled. Recorded payments require refund review. "
                        + "Notices are sent separately."
                : "Pending registrations will be cancelled. Confirmed participants remain available for attendance records.";
        if (!AdminView.confirm(table, "Change event status",
                "Mark " + selected.details().name() + " as " + status + "?\n" + warning)) return;
        AdminView.run(message, () -> {
            operations.setEventStatus(selected.id(), status);
            loadEvents();
            AdminView.feedback(message, "Event marked " + status + ".", false);
        });
    }

    private void loadEvents() throws SQLException {
        List<ManagedEvent> loadedEvents = operations.listEvents();
        List<EventCampaign> campaigns = operations.listEventCampaigns();
        events.setAll(loadedEvents);
        campaignField.getItems().setAll(campaigns);
        applyFilter();
        table.getSelectionModel().clearSelection();
        showEditor(null);
    }

    private void applyFilter() {
        String query = AdminView.searchText(searchField.getText());
        String status = statusFilter.getValue();
        filtered.setPredicate(event ->
                AdminView.searchText(event.details().name()).contains(query)
                        && ("All statuses".equals(status) || event.status().name().equals(status)));
    }

    private void showEditor(ManagedEvent selected) {
        boolean creating = selected == null;
        editorTitle.setText(creating ? "Create event" : "Edit event");
        typeField.getItems().setAll("Workshop", "Fundraiser");
        if (!creating && "GENERAL".equals(selected.type())) {
            typeField.getItems().add("General");
        }
        typeField.setValue(creating ? null : typeLabel(selected.type()));
        typeField.setDisable(!creating);

        EventDetails details = creating ? null : selected.details();
        nameField.setText(creating ? "" : details.name());
        descriptionField.setText(creating ? "" : text(details.description()));
        locationField.setText(creating ? "" : details.location());
        dateField.setValue(creating ? null : new Date(details.date().getTime()).toLocalDate());
        startTimeField.setText(creating ? "" : TIME.format(details.startTime().toLocalTime()));
        endTimeField.setText(creating ? "" : TIME.format(details.endTime().toLocalTime()));
        capacityField.setText(creating ? "" : Integer.toString(details.capacity()));
        ticketPriceField.setText(creating ? "0.00" : money(details.ticketPrice()));
        instructorField.setText(creating ? "" : text(details.instructor()));
        topicField.setText(creating ? "" : text(details.topic()));
        prerequisiteSkillsField.setText(creating ? "" : text(details.prerequisiteSkills()));
        fundraisingGoalField.setText(creating ? "0.00" : money(details.fundraisingGoal()));
        campaignField.setValue(creating ? campaignField.getItems().stream()
                .filter(campaign -> campaign.id() == null).findFirst().orElse(null)
                : campaignField.getItems().stream()
                .filter(campaign -> Objects.equals(campaign.id(), selected.campaignId())).findFirst().orElse(null));

        saveButton.setText(creating ? "Create event" : "Save changes");
        saveButton.setDisable(!creating && selected.status() != EventStatus.UPCOMING);
        completeEventButton.setDisable(creating || selected.status() != EventStatus.UPCOMING);
        cancelEventButton.setDisable(creating || selected.status() != EventStatus.UPCOMING);
    }

    private EventDetails readDetails() {
        if (typeField.getValue() == null) {
            throw new IllegalArgumentException("Choose an event type.");
        }
        if (dateField.getValue() == null) {
            throw new IllegalArgumentException("Choose an event date.");
        }
        LocalTime start;
        LocalTime end;
        int capacity;
        try {
            start = LocalTime.parse(startTimeField.getText().strip(), TIME);
            end = LocalTime.parse(endTimeField.getText().strip(), TIME);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Enter times as HH:mm, for example 09:00.");
        }
        try {
            capacity = Integer.parseInt(capacityField.getText().strip());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Capacity must be a whole number.");
        }
        String type = typeField.getValue();
        return new EventDetails(nameField.getText().strip(), descriptionField.getText().strip(),
                locationField.getText().strip(), Date.valueOf(dateField.getValue()), Time.valueOf(start),
                Time.valueOf(end), capacity, parseMoney(ticketPriceField.getText(), "Ticket price"),
                "Workshop".equals(type) ? instructorField.getText().strip() : "",
                "Workshop".equals(type) ? topicField.getText().strip() : "",
                "Workshop".equals(type) ? prerequisiteSkillsField.getText().strip() : "",
                "Fundraiser".equals(type) ? parseMoney(fundraisingGoalField.getText(), "Fundraising goal") : 0f);
    }

    private float parseMoney(String input, String label) {
        try {
            BigDecimal amount = new BigDecimal(input.isBlank() ? "0" : input.strip())
                    .setScale(2, java.math.RoundingMode.UNNECESSARY);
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

    private void showSection(VBox section, boolean visible) {
        section.setVisible(visible);
        section.setManaged(visible);
    }

    private String typeLabel(String type) {
        return switch (type) {
            case "WORKSHOP" -> "Workshop";
            case "FUNDRAISER" -> "Fundraiser";
            default -> "General";
        };
    }

    private String money(float amount) {
        return new BigDecimal(Float.toString(amount)).setScale(2).toPlainString();
    }

    private String text(String value) {
        return value == null ? "" : value;
    }
}
