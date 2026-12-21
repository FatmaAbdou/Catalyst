package org.catalyst.controller;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.catalyst.model.admin.LookupCatalog;
import org.catalyst.model.admin.LookupEntry;
import org.catalyst.service.AdminOperations;
import org.catalyst.view.SceneManager;

import java.sql.SQLException;

public final class AdminLookupController {
    private final AdminOperations operations;
    private final ObservableList<LookupEntry> entries = FXCollections.observableArrayList();
    private final FilteredList<LookupEntry> filtered = new FilteredList<>(entries);
    private LookupCatalog catalog;

    @FXML private TableView<LookupEntry> table;
    @FXML private TableColumn<LookupEntry, String> nameColumn;
    @FXML private TableColumn<LookupEntry, String> descriptionColumn;
    @FXML private TableColumn<LookupEntry, String> statusColumn;
    @FXML private TextField searchField;
    @FXML private Label editorTitle;
    @FXML private Label descriptionLabel;
    @FXML private TextField nameField;
    @FXML private TextArea descriptionField;
    @FXML private Button saveButton;
    @FXML private Button toggleStatusButton;
    @FXML private Button deleteButton;
    @FXML private Label message;

    public AdminLookupController(SceneManager sceneManager) {
        operations = sceneManager.getAdminOperations();
    }

    @FXML
    private void initialize() {
        AdminView.configureTable(table, "No matching entries.");
        AdminView.column(nameColumn, LookupEntry::name);
        AdminView.column(descriptionColumn, LookupEntry::description);
        AdminView.column(statusColumn, entry -> entry.active() ? "Active" : "Retired");
        AdminView.setTableItems(table, filtered);
        searchField.textProperty().addListener((observable, previous, value) -> {
            String query = AdminView.searchText(value);
            filtered.setPredicate(entry -> AdminView.searchText(entry.name()).contains(query)
                    || AdminView.searchText(entry.description()).contains(query));
        });
        table.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> showEditor(selected));
    }

    void configure(LookupCatalog catalog) {
        this.catalog = catalog;
        boolean hasDescription = catalog == LookupCatalog.ASSISTANCE_CATEGORIES;
        descriptionColumn.setVisible(hasDescription);
        descriptionLabel.setVisible(hasDescription);
        descriptionLabel.setManaged(hasDescription);
        descriptionField.setVisible(hasDescription);
        descriptionField.setManaged(hasDescription);
        showEditor(null);
    }

    @FXML void refresh() {
        AdminView.run(message, () -> {
            loadEntries();
            AdminView.feedback(message, "", false);
        });
    }

    @FXML private void newEntry() {
        table.getSelectionModel().clearSelection();
        showEditor(null);
        AdminView.feedback(message, "", false);
        nameField.requestFocus();
    }

    @FXML private void save() {
        AdminView.run(message, () -> {
            LookupEntry selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                operations.createLookupEntry(catalog, nameField.getText(), descriptionField.getText());
            } else {
                operations.updateLookupEntry(catalog, selected.id(), nameField.getText(), descriptionField.getText());
            }
            loadEntries();
            AdminView.feedback(message, selected == null ? "Entry created." : "Entry updated.", false);
        });
    }

    @FXML private void toggleStatus() {
        LookupEntry selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        AdminView.run(message, () -> {
            operations.setLookupEntryActive(catalog, selected.id(), !selected.active());
            loadEntries();
            AdminView.feedback(message, selected.active() ? "Entry retired." : "Entry reactivated.", false);
        });
    }

    @FXML private void delete() {
        LookupEntry selected = table.getSelectionModel().getSelectedItem();
        if (selected == null || !AdminView.confirm(table, "Delete entry",
                "Permanently delete " + selected.name() + "?")) {
            return;
        }
        AdminView.run(message, () -> {
            operations.deleteLookupEntry(catalog, selected.id());
            loadEntries();
            AdminView.feedback(message, "Entry deleted.", false);
        });
    }

    private void loadEntries() throws SQLException {
        entries.setAll(operations.listLookupEntries(catalog));
        table.getSelectionModel().clearSelection();
        showEditor(null);
    }

    private void showEditor(LookupEntry selected) {
        boolean creating = selected == null;
        editorTitle.setText(creating ? "New " + AdminView.searchText(catalog.entryLabel())
                : "Edit " + AdminView.searchText(catalog.entryLabel()));
        nameField.setText(creating ? "" : selected.name());
        descriptionField.setText(creating ? "" : selected.description());
        saveButton.setText(creating ? "Create entry" : "Save changes");
        toggleStatusButton.setDisable(creating);
        toggleStatusButton.setText(creating || selected.active() ? "Retire" : "Reactivate");
        deleteButton.setDisable(creating);
    }
}
