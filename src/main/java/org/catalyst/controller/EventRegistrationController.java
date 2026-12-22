package org.catalyst.controller;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import org.catalyst.model.Event.AvailableEvent;
import org.catalyst.model.Event.EventRegistrationSummary;
import org.catalyst.model.payment.PaymentMethod;
import org.catalyst.model.payment.PaymentStrategy;
import org.catalyst.model.user.User;
import org.catalyst.service.EventRegistrationService;
import org.catalyst.view.SceneManager;

import java.io.IOException;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class EventRegistrationController {
    private static final Logger LOG = Logger.getLogger(EventRegistrationController.class.getName());
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
    private final SceneManager sceneManager;
    private final EventRegistrationService service;
    private final User actor;
    private List<AvailableEvent> available = List.of();
    private List<EventRegistrationSummary> registrations = List.of();
    private boolean busy;

    private record ScreenData(List<AvailableEvent> events, List<EventRegistrationSummary> registrations) {}
    @FunctionalInterface private interface DatabaseAction<T> { T run() throws Exception; }

    @FXML private VBox contentBox;
    @FXML private Label messageLabel;
    @FXML private Label selectedEventLabel;
    @FXML private Label paymentDetailLabel;
    @FXML private VBox paymentBox;
    @FXML private TextArea eventDetailsArea;
    @FXML private TextField searchField;
    @FXML private PasswordField paymentDetailField;
    @FXML private ComboBox<PaymentMethod> paymentMethodBox;
    @FXML private Button refreshButton;
    @FXML private Button registerButton;
    @FXML private Button cancelRegistrationButton;
    @FXML private Button viewTicketButton;
    @FXML private TableView<AvailableEvent> eventsTable;
    @FXML private TableColumn<AvailableEvent, String> nameColumn;
    @FXML private TableColumn<AvailableEvent, String> dateColumn;
    @FXML private TableColumn<AvailableEvent, String> locationColumn;
    @FXML private TableColumn<AvailableEvent, Integer> seatsColumn;
    @FXML private TableColumn<AvailableEvent, String> priceColumn;
    @FXML private TableView<EventRegistrationSummary> registrationsTable;
    @FXML private TableColumn<EventRegistrationSummary, String> myEventColumn;
    @FXML private TableColumn<EventRegistrationSummary, String> myDateColumn;
    @FXML private TableColumn<EventRegistrationSummary, String> myStatusColumn;
    @FXML private TableColumn<EventRegistrationSummary, String> myPaymentColumn;
    @FXML private TableColumn<EventRegistrationSummary, String> myTicketColumn;

    public EventRegistrationController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
        this.service = sceneManager.getEventRegistrationService();
        this.actor = sceneManager.getCurrentUser();
    }

    @FXML
    private void initialize() {
        requireSession();
        nameColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().name()));
        dateColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(DATE.format(row.getValue().startsAt())));
        locationColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().location()));
        seatsColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().availableSeats()));
        priceColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(
                row.getValue().ticketPrice().signum() == 0 ? "Free" : row.getValue().ticketPrice().toPlainString()));
        myEventColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().eventName()));
        myDateColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(DATE.format(row.getValue().startsAt())));
        myStatusColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().registrationStatus()));
        myPaymentColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(
                row.getValue().paymentStatus() == null ? "Not required" : row.getValue().paymentStatus()));
        myTicketColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(
                ticketAvailable(row.getValue()) ? row.getValue().ticketReference() : "—"));
        paymentMethodBox.getItems().setAll(PaymentMethod.CARD, PaymentMethod.INSTAPAY);
        paymentMethodBox.valueProperty().addListener((observable, before, after) -> {
            paymentDetailField.clear();
            paymentDetailLabel.setText(after == PaymentMethod.INSTAPAY ? "Test InstaPay handle" : "Test card number");
        });
        paymentMethodBox.setValue(PaymentMethod.CARD);
        eventsTable.getSelectionModel().selectedItemProperty().addListener((observable, before, after) -> updateSelection());
        registrationsTable.getSelectionModel().selectedItemProperty().addListener((observable, before, after) -> updateButtons());
        searchField.textProperty().addListener((observable, before, after) -> filterEvents());
        loadData(null);
    }

    @FXML
    private void refresh() {
        loadData(null);
    }

    private void loadData(String successMessage) {
        runAsync(() -> new ScreenData(service.listAvailableEvents(actor), service.listMyRegistrations(actor)), data -> {
            available = data.events();
            registrations = data.registrations();
            registrationsTable.getItems().setAll(registrations);
            filterEvents();
            updateSelection();
            message(successMessage == null ? "Choose an event to register. Payment methods use simulated results." : successMessage, false);
        });
    }

    @FXML
    private void register() {
        requireSession();
        AvailableEvent event = eventsTable.getSelectionModel().getSelectedItem();
        if (event == null || busy) return;
        PaymentStrategy strategy = event.ticketPrice().signum() == 0 ? null
                : sceneManager.getPaymentStrategies().get(paymentMethodBox.getValue());
        String paymentDetail = paymentDetailField.getText().trim();
        paymentDetailField.clear();
        if (strategy != null) {
            try {
                strategy.validate(paymentDetail);
            } catch (IllegalArgumentException exception) {
                message(exception.getMessage(), true);
                return;
            }
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Register for " + event.name() + "?\nAmount: " + event.ticketPrice().toPlainString()
                        + (strategy == null ? " (free)" : "\nPayment will be simulated."), ButtonType.OK, ButtonType.CANCEL);
        confirmation.initOwner(sceneManager.getStage());
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        runAsync(() -> service.register(actor, event.eventId(), strategy, paymentDetail, event.ticketPrice()), registrationId -> {
            loadData("Registration " + registrationId + " saved. Check its status in My registrations.");
        });
    }

    @FXML
    private void cancelRegistration() {
        requireSession();
        EventRegistrationSummary registration = registrationsTable.getSelectionModel().getSelectedItem();
        if (registration == null || busy) return;
        // Refund handling needs its own workflow before cancelling confirmed paid signups.
        if ("CONFIRMED".equals(registration.paymentStatus())) {
            message("This registration has a confirmed payment. Contact the organizer for cancellation and refund review.", true);
            return;
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Cancel your registration for " + registration.eventName() + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirmation.initOwner(sceneManager.getStage());
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        runAsync(() -> {
            service.cancelRegistration(actor, registration.registrationId());
            return registration.registrationId();
        }, id -> loadData("Registration " + id + " cancelled."));
    }

    @FXML
    private void viewTicket() {
        EventRegistrationSummary registration = registrationsTable.getSelectionModel().getSelectedItem();
        if (registration == null || !ticketAvailable(registration)) return;
        Alert ticket = new Alert(Alert.AlertType.INFORMATION);
        ticket.initOwner(sceneManager.getStage());
        ticket.setTitle("Event ticket");
        ticket.setHeaderText(registration.eventName());
        TextArea details = new TextArea("Participant: " + actor.getName() + "\nDate: " + DATE.format(registration.startsAt())
                + "\nLocation: " + registration.location() + "\nTicket: " + registration.ticketReference());
        details.setEditable(false);
        details.setWrapText(true);
        details.setPrefRowCount(6);
        ticket.getDialogPane().setContent(details);
        ticket.showAndWait();
    }

    private void filterEvents() {
        String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
        eventsTable.getItems().setAll(available.stream()
                .filter(event -> event.name().toLowerCase(Locale.ROOT).contains(query)).toList());
    }

    private void updateSelection() {
        AvailableEvent event = eventsTable.getSelectionModel().getSelectedItem();
        paymentDetailField.clear();
        boolean paid = event != null && event.ticketPrice().signum() > 0;
        paymentBox.setVisible(paid);
        paymentBox.setManaged(paid);
        selectedEventLabel.setText(event == null ? "Select an upcoming event" : event.name());
        eventDetailsArea.setText(event == null ? "" : (event.description() == null ? "" : event.description())
                + "\n\n" + event.location() + "\n" + DATE.format(event.startsAt())
                + " – " + event.endsAt().toLocalTime() + "\nAvailable seats: " + event.availableSeats());
        registerButton.setText(paid ? "Pay and register  →" : "Register for free  →");
        updateButtons();
    }

    private void updateButtons() {
        AvailableEvent event = eventsTable.getSelectionModel().getSelectedItem();
        boolean alreadyRegistered = event != null && registrations.stream().anyMatch(registration ->
                registration.eventId() == event.eventId() && !"CANCELLED".equals(registration.registrationStatus()));
        registerButton.setDisable(busy || event == null || event.availableSeats() == 0 || alreadyRegistered);
        EventRegistrationSummary registration = registrationsTable.getSelectionModel().getSelectedItem();
        cancelRegistrationButton.setDisable(busy || registration == null || "CANCELLED".equals(registration.registrationStatus()));
        viewTicketButton.setDisable(busy || registration == null || !ticketAvailable(registration));
    }

    private boolean ticketAvailable(EventRegistrationSummary registration) {
        return "CONFIRMED".equals(registration.registrationStatus())
                && !"CANCELLED".equals(registration.eventStatus())
                && registration.ticketReference() != null;
    }

    private <T> void runAsync(DatabaseAction<T> action, Consumer<T> onSuccess) {
        requireSession();
        if (busy) return;
        busy = true;
        contentBox.setDisable(true);
        refreshButton.setDisable(true);
        message("Working…", false);
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return action.run(); }
        };
        task.setOnSucceeded(event -> {
            finishTask();
            if (sceneManager.getCurrentUser() == actor) onSuccess.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            finishTask();
            Throwable error = task.getException();
            LOG.log(Level.WARNING, "Event registration action failed.", error);
            if (sceneManager.getCurrentUser() != actor) return;
            String text = error instanceof SQLException
                    ? "Could not confirm the operation. Refresh My registrations before trying again."
                    : error.getMessage();
            message(text == null ? "The operation could not be completed." : text, true);
        });
        Thread worker = new Thread(task, "event-registration-ui");
        worker.setDaemon(true);
        worker.start();
    }

    private void finishTask() {
        busy = false;
        contentBox.setDisable(false);
        refreshButton.setDisable(false);
        updateButtons();
    }

    private void requireSession() {
        if (sceneManager.getCurrentUser() != actor || !service.canRegister(actor)) {
            throw new SecurityException("Sign in as a donor or volunteer.");
        }
    }

    private void message(String text, boolean error) {
        messageLabel.getStyleClass().remove("error-message");
        if (error) messageLabel.getStyleClass().add("error-message");
        messageLabel.setText(text);
    }

    @FXML
    private void goHome() {
        try {
            sceneManager.showWelcome();
        } catch (IOException exception) {
            LOG.log(Level.WARNING, "Could not open Home.", exception);
            message("Could not open Home.", true);
        }
    }
}