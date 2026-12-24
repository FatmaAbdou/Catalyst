package org.catalyst.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.sql.SQLException;
import java.util.Locale;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Shared table and feedback behavior for the admin tabs. */
final class AdminView {
    private static final Logger LOGGER = Logger.getLogger(AdminView.class.getName());

    private AdminView() {
    }

    static <T> void column(TableColumn<T, String> column, Function<T, String> text) {
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue())));
    }

    static void configureTable(TableView<?> table, String placeholder) {
        table.setPlaceholder(new Label(placeholder));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    static <T> void setTableItems(TableView<T> table, FilteredList<T> items) {
        SortedList<T> sorted = new SortedList<>(items);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
    }

    static String searchText(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }

    static boolean confirm(Node owner, String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.CANCEL, ButtonType.OK);
        alert.initOwner(owner.getScene().getWindow());
        alert.setTitle(title);
        alert.setHeaderText(title);
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    static void feedback(Label label, String message, boolean error) {
        label.getStyleClass().removeAll("error-message", "success-message");
        label.getStyleClass().add(error ? "error-message" : "success-message");
        label.setText(message);
    }

    static void run(Label label, Action action) {
        try {
            action.run();
        } catch (IllegalArgumentException | SecurityException exception) {
            feedback(label, exception.getMessage(), true);
        } catch (IllegalStateException exception) {
            feedback(label, exception.getMessage(), true);
        } catch (SQLException exception) {
            LOGGER.log(Level.WARNING, "An administrative database operation failed.", exception);
            feedback(label, "The database operation could not be completed. Refresh and try again.", true);
        }
    }

    @FunctionalInterface
    interface Action {
        void run() throws SQLException;
    }
}
