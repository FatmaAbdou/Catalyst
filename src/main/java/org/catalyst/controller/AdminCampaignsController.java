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
import org.catalyst.model.admin.CampaignDetails;
import org.catalyst.model.admin.CampaignStatus;
import org.catalyst.model.admin.CampaignSummary;
import org.catalyst.model.admin.LookupCatalog;
import org.catalyst.model.admin.LookupEntry;
import org.catalyst.service.AdminOperations;
import org.catalyst.view.SceneManager;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;

public final class AdminCampaignsController {
    private static final LookupEntry ALL_CATEGORIES = new LookupEntry(0, "All categories", null, true);

    private final AdminOperations operations;
    private final ObservableList<CampaignSummary> campaigns = FXCollections.observableArrayList();
    private final FilteredList<CampaignSummary> filtered = new FilteredList<>(campaigns);
    private List<LookupEntry> categories = List.of();

    @FXML private TableView<CampaignSummary> table;
    @FXML private TableColumn<CampaignSummary, String> nameColumn;
    @FXML private TableColumn<CampaignSummary, String> categoryColumn;
    @FXML private TableColumn<CampaignSummary, String> startColumn;
    @FXML private TableColumn<CampaignSummary, String> statusColumn;
    @FXML private TextField searchField;
    @FXML private ComboBox<LookupEntry> categoryFilter;
    @FXML private ComboBox<String> statusFilter;
    @FXML private Label editorTitle;
    @FXML private TextField nameField;
    @FXML private TextArea descriptionField;
    @FXML private ComboBox<LookupEntry> categoryField;
    @FXML private DatePicker startField;
    @FXML private DatePicker endField;
    @FXML private TextField targetField;
    @FXML private ComboBox<CampaignStatus> statusField;
    @FXML private Button saveButton;
    @FXML private Button deleteButton;
    @FXML private Label message;

    public AdminCampaignsController(SceneManager sceneManager) {
        operations = sceneManager.getAdminOperations();
    }

    @FXML
    private void initialize() {
        AdminView.configureTable(table, "No matching campaigns.");
        AdminView.column(nameColumn, CampaignSummary::name);
        AdminView.column(categoryColumn, CampaignSummary::categoryName);
        AdminView.column(startColumn, campaign -> campaign.startDate().toString());
        AdminView.column(statusColumn, campaign -> campaign.status().toString());
        AdminView.setTableItems(table, filtered);
        table.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> showEditor(selected));

        statusFilter.getItems().add("All statuses");
        statusFilter.getItems().addAll(Arrays.stream(CampaignStatus.values()).map(CampaignStatus::toString).toList());
        statusFilter.getSelectionModel().selectFirst();
        categoryFilter.getItems().setAll(ALL_CATEGORIES);
        categoryFilter.setValue(ALL_CATEGORIES);
        searchField.textProperty().addListener((observable, previous, value) -> applyFilter());
        categoryFilter.valueProperty().addListener((observable, previous, value) -> applyFilter());
        statusFilter.valueProperty().addListener((observable, previous, value) -> applyFilter());
        showEditor(null);
    }

    @FXML void refresh() {
        AdminView.run(message, () -> {
            loadCampaigns();
            AdminView.feedback(message, categories.stream().noneMatch(LookupEntry::active)
                    ? "Add an active assistance category before creating a campaign." : "", false);
        });
    }

    @FXML private void newCampaign() {
        table.getSelectionModel().clearSelection();
        showEditor(null);
        AdminView.feedback(message, "", false);
        nameField.requestFocus();
    }

    @FXML private void save() {
        AdminView.run(message, () -> {
            CampaignSummary selected = table.getSelectionModel().getSelectedItem();
            CampaignDetails details = readDetails();
            if (selected == null) {
                operations.createCampaign(details);
            } else {
                operations.updateCampaign(selected.id(), details, selected.status(), statusField.getValue());
            }
            loadCampaigns();
            AdminView.feedback(message, selected == null ? "Draft created." : "Campaign updated.", false);
        });
    }

    @FXML private void delete() {
        CampaignSummary selected = table.getSelectionModel().getSelectedItem();
        if (selected == null || selected.status() != CampaignStatus.DRAFT
                || !AdminView.confirm(table, "Delete draft", "Permanently delete " + selected.name() + "?")) {
            return;
        }
        AdminView.run(message, () -> {
            operations.deleteDraftCampaign(selected.id());
            loadCampaigns();
            AdminView.feedback(message, "Draft deleted.", false);
        });
    }

    private CampaignDetails readDetails() {
        try {
            startField.commitValue();
            endField.commitValue();
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Choose valid start and end dates.", exception);
        }

        BigDecimal target = null;
        String targetText = targetField.getText().strip();
        if (!targetText.isEmpty()) {
            try {
                target = new BigDecimal(targetText);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Enter a valid fundraising target.", exception);
            }
        }
        LookupEntry category = categoryField.getValue();
        return new CampaignDetails(nameField.getText(), descriptionField.getText(),
                category == null ? 0 : category.id(), startField.getValue(), endField.getValue(), target);
    }

    private void loadCampaigns() throws SQLException {
        var loadedCategories = operations.listLookupEntries(LookupCatalog.ASSISTANCE_CATEGORIES);
        var loadedCampaigns = operations.listCampaigns();
        LookupEntry currentFilter = categoryFilter.getValue();
        categories = loadedCategories;
        categoryFilter.getItems().setAll(ALL_CATEGORIES);
        categoryFilter.getItems().addAll(categories);
        categoryFilter.setValue(categories.stream().filter(entry -> currentFilter != null && entry.id() == currentFilter.id())
                .findFirst().orElse(ALL_CATEGORIES));
        campaigns.setAll(loadedCampaigns);
        table.getSelectionModel().clearSelection();
        showEditor(null);
    }

    private void applyFilter() {
        String query = AdminView.searchText(searchField.getText());
        LookupEntry category = categoryFilter.getValue();
        String status = statusFilter.getValue();
        filtered.setPredicate(campaign ->
                (category == null || category.id() == 0 || category.id() == campaign.categoryId())
                && ("All statuses".equals(status) || campaign.status().toString().equals(status))
                && AdminView.searchText(campaign.name()).contains(query));
    }

    private void showEditor(CampaignSummary selected) {
        boolean creating = selected == null;
        editorTitle.setText(creating ? "New campaign" : "Edit campaign");
        nameField.setText(creating ? "" : selected.name());
        descriptionField.setText(creating ? "" : selected.description());
        startField.setValue(creating ? null : selected.startDate());
        endField.setValue(creating ? null : selected.endDate());
        targetField.setText(creating || selected.fundraisingTarget() == null ? "" : selected.fundraisingTarget().toPlainString());

        categoryField.getItems().setAll(categories.stream()
                .filter(entry -> entry.active() || !creating && entry.id() == selected.categoryId()).toList());
        categoryField.setValue(creating ? null : categoryField.getItems().stream()
                .filter(entry -> entry.id() == selected.categoryId()).findFirst().orElse(null));

        CampaignStatus status = creating ? CampaignStatus.DRAFT : selected.status();
        statusField.getItems().setAll(Arrays.stream(CampaignStatus.values()).filter(status::canChangeTo).toList());
        statusField.setValue(status);
        statusField.setDisable(creating || status == CampaignStatus.COMPLETED);
        saveButton.setText(creating ? "Create draft" : "Save changes");
        deleteButton.setDisable(creating || status != CampaignStatus.DRAFT);
    }
}
