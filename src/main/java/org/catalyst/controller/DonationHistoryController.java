package org.catalyst.controller;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.catalyst.model.donation.DonationRecord;
import org.catalyst.model.donation.DonationTemplate;
import org.catalyst.model.donation.DonationType;
import org.catalyst.model.user.DonationOfficer;
import org.catalyst.model.user.Donor;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.DonationRepository;
import org.catalyst.view.SceneManager;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Officers and admins see all donations and donor details; donors see only their own. */
public final class DonationHistoryController {
    private static final Logger LOGGER = Logger.getLogger(DonationHistoryController.class.getName());

    private final DonationRepository repository;
    private final User user;
    private List<DonationRecord> records = List.of();

    @FXML private TextField searchField;
    @FXML private TableView<DonationRecord> table;
    @FXML private TableColumn<DonationRecord, String> dateColumn;
    @FXML private TableColumn<DonationRecord, String> referenceColumn;
    @FXML private TableColumn<DonationRecord, String> donorColumn;
    @FXML private TableColumn<DonationRecord, String> typeColumn;
    @FXML private TableColumn<DonationRecord, String> detailsColumn;
    @FXML private TableColumn<DonationRecord, String> methodColumn;
    @FXML private Label donorLabel;
    @FXML private Label statusLabel;
    @FXML private TextArea receiptArea;

    public DonationHistoryController(SceneManager sceneManager) {
        this.repository = sceneManager.getDonationRepository();
        this.user = sceneManager.getCurrentUser();
    }

    @FXML
    private void initialize() {
        dateColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().date().toString()));
        referenceColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().reference()));
        donorColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().donorName()));
        typeColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().type().toString()));
        detailsColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().details()));
        methodColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().method()));

        boolean officer = seesAll();
        donorColumn.setVisible(officer);
        searchField.setVisible(officer);
        searchField.setManaged(officer);
        donorLabel.setVisible(officer);
        donorLabel.setManaged(officer);

        searchField.textProperty().addListener((observable, before, after) -> filter());
        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, before, after) -> show(after));
        load();
    }

    @FXML
    public void load() {
        try {
            if (seesAll()) {
                records = repository.findAll();
            } else if (user instanceof Donor) {
                records = repository.findByDonor(user.getId());
            }
            filter();
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "Could not load donations.", exception);
            statusLabel.setText("Donations could not be loaded. Please try again.");
        }
    }

    /** Officers and administrators see every donation. */
    private boolean seesAll() {
        return user instanceof DonationOfficer || user.getUserType() == UserType.ADMINISTRATOR;
    }

    private void filter() {
        String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
        table.getItems().setAll(records.stream()
                .filter(record -> (record.donorName() + " " + record.email()).toLowerCase(Locale.ROOT)
                        .contains(query))
                .toList());
        statusLabel.setText(table.getItems().size() + " donation(s)");
        show(null);
    }

    private void show(DonationRecord selected) {
        receiptArea.setText(selected == null ? "" : selected.receiptText());
        donorLabel.setText(selected == null ? "Select a donation to see the donor." : donorSummary(selected));
    }

    private String donorSummary(DonationRecord selected) {
        List<DonationRecord> own = records.stream()
                .filter(record -> record.donorId() == selected.donorId())
                .toList();
        BigDecimal money = own.stream()
                .filter(record -> record.type() == DonationType.MONETARY)
                .map(DonationRecord::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return "Donor: " + selected.donorName()
                + "\nEmail: " + orDash(selected.email())
                + "\nContact: " + orDash(selected.contact())
                + "\nOrganization: " + orDash(selected.organization())
                + "\nDonations: " + own.size()
                + "\nTotal money given: " + DonationTemplate.CURRENCY + " " + money.toPlainString();
    }

    private String orDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}