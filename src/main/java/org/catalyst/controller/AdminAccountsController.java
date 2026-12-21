package org.catalyst.controller;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;
import org.catalyst.model.user.AccountDetails;
import org.catalyst.model.user.AccountSummary;
import org.catalyst.model.user.UserType;
import org.catalyst.service.AdminOperations;
import org.catalyst.view.SceneManager;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

public final class AdminAccountsController {
    private final SceneManager sceneManager;
    private final AdminOperations operations;
    private final ObservableList<AccountSummary> accounts = FXCollections.observableArrayList();
    private final FilteredList<AccountSummary> filtered = new FilteredList<>(accounts);

    @FXML private TableView<AccountSummary> table;
    @FXML private TableColumn<AccountSummary, String> nameColumn;
    @FXML private TableColumn<AccountSummary, String> emailColumn;
    @FXML private TableColumn<AccountSummary, String> roleColumn;
    @FXML private TableColumn<AccountSummary, String> statusColumn;
    @FXML private TextField searchField;
    @FXML private ComboBox<String> roleFilter;
    @FXML private ComboBox<String> statusFilter;
    @FXML private Label editorTitle;
    @FXML private TextField nameField;
    @FXML private TextField emailField;
    @FXML private TextField contactField;
    @FXML private ComboBox<UserType> roleField;
    @FXML private Label passwordLabel;
    @FXML private PasswordField passwordField;
    @FXML private CheckBox activeField;
    @FXML private Button saveButton;
    @FXML private Label message;

    public AdminAccountsController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
        this.operations = sceneManager.getAdminOperations();
    }

    @FXML
    private void initialize() {
        AdminView.configureTable(table, "No matching accounts.");
        AdminView.column(nameColumn, AccountSummary::name);
        AdminView.column(emailColumn, AccountSummary::email);
        AdminView.column(roleColumn, account -> account.role() == null ? "Unassigned" : account.role().displayName());
        AdminView.column(statusColumn, account -> account.active() ? "Active" : "Inactive");
        AdminView.setTableItems(table, filtered);
        table.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> showEditor(selected));

        roleField.setConverter(roleNames());
        roleFilter.getItems().add("All roles");
        roleFilter.getItems().addAll(Arrays.stream(UserType.values()).map(UserType::displayName).toList());
        roleFilter.getSelectionModel().selectFirst();
        statusFilter.getItems().setAll("All statuses", "Active", "Inactive");
        statusFilter.getSelectionModel().selectFirst();
        searchField.textProperty().addListener((observable, previous, value) -> applyFilter());
        roleFilter.valueProperty().addListener((observable, previous, value) -> applyFilter());
        statusFilter.valueProperty().addListener((observable, previous, value) -> applyFilter());
        showEditor(null);
        refresh();
    }

    private StringConverter<UserType> roleNames() {
        return new StringConverter<>() {
            @Override public String toString(UserType role) {
                return role == null ? "" : role.displayName();
            }

            @Override public UserType fromString(String label) {
                return Arrays.stream(UserType.values()).filter(role -> role.displayName().equals(label))
                        .findFirst().orElse(null);
            }
        };
    }

    @FXML private void newAccount() {
        table.getSelectionModel().clearSelection();
        showEditor(null);
        AdminView.feedback(message, "", false);
        nameField.requestFocus();
    }

    @FXML private void refresh() {
        AdminView.run(message, () -> {
            loadAccounts();
            AdminView.feedback(message, "", false);
        });
    }

    @FXML private void save() {
        AdminView.run(message, () -> {
            var selected = table.getSelectionModel().getSelectedItem();
            var details = new AccountDetails(nameField.getText(), emailField.getText(), contactField.getText());
            UserType role = roleField.getValue();
            if (selected == null) {
                try {
                    operations.createStaff(details, role, passwordField.getText().toCharArray());
                } finally {
                    passwordField.clear();
                }
            } else {
                operations.updateAccount(selected.id(), details, role, activeField.isSelected());
                if (changesOwnAccess(selected, role)) {
                    sceneManager.setCurrentUser(null);
                    accounts.clear();
                    saveButton.setDisable(true);
                    try {
                        sceneManager.showLogin();
                    } catch (IOException exception) {
                        AdminView.feedback(message, "Your access changed. You are now signed out.", true);
                    }
                    return;
                }
            }
            loadAccounts();
            AdminView.feedback(message, selected == null ? "Staff account created." : "Account updated.", false);
        });
    }

    private boolean changesOwnAccess(AccountSummary selected, UserType role) {
        var currentUser = sceneManager.getCurrentUser();
        return currentUser != null && selected.id() == currentUser.getId()
                && (!activeField.isSelected() || role != UserType.ADMINISTRATOR);
    }

    private void loadAccounts() throws SQLException {
        var loaded = operations.listAccounts();
        accounts.setAll(loaded);
        table.getSelectionModel().clearSelection();
        showEditor(null);
    }

    private void applyFilter() {
        String query = AdminView.searchText(searchField.getText());
        String role = roleFilter.getValue();
        String status = statusFilter.getValue();
        filtered.setPredicate(account ->
                ("All roles".equals(role) || account.role() != null && account.role().displayName().equals(role))
                && (!"Active".equals(status) || account.active())
                && (!"Inactive".equals(status) || !account.active())
                && (AdminView.searchText(account.name()).contains(query)
                || AdminView.searchText(account.email()).contains(query)));
    }

    private void showEditor(AccountSummary selected) {
        boolean creating = selected == null;
        editorTitle.setText(creating ? "Create staff account" : "Edit account");
        saveButton.setText(creating ? "Create account" : "Save changes");
        nameField.setText(creating ? "" : selected.name());
        emailField.setText(creating ? "" : selected.email());
        contactField.setText(creating ? "" : selected.contactInfo());
        passwordField.clear();
        passwordField.setVisible(creating);
        passwordField.setManaged(creating);
        passwordLabel.setVisible(creating);
        passwordLabel.setManaged(creating);
        activeField.setVisible(!creating);
        activeField.setManaged(!creating);
        activeField.setSelected(creating || selected.active());
        UserType role = creating ? null : selected.role();
        boolean editableRole = creating || role != null && role.isStaff();
        roleField.getItems().setAll(editableRole
                ? Arrays.stream(UserType.values()).filter(UserType::isStaff).toList()
                : role == null ? List.of() : List.of(role));
        roleField.setDisable(!editableRole);
        roleField.setValue(role);
    }
}
