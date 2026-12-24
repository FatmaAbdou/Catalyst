package org.catalyst.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import org.catalyst.model.admin.LookupCatalog;
import org.catalyst.view.SceneManager;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class AdminController {
    private static final Logger LOGGER = Logger.getLogger(AdminController.class.getName());

    private final SceneManager sceneManager;

    @FXML private Label navigationMessage;
    @FXML private Tab categoriesTab;
    @FXML private Tab skillsTab;
    @FXML private Tab campaignsTab;
    @FXML private Tab eventsTab;
    @FXML private AdminCampaignsController campaignsController;
    @FXML private AdminEventsController eventsController;
    @FXML private AdminLookupController categoriesController;
    @FXML private AdminLookupController skillsController;

    public AdminController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
    }

    @FXML
    private void initialize() {
        configureLookup(categoriesTab, categoriesController, LookupCatalog.ASSISTANCE_CATEGORIES);
        configureLookup(skillsTab, skillsController, LookupCatalog.VOLUNTEER_SKILLS);
        campaignsTab.selectedProperty().addListener((observable, previous, selected) -> {
            if (selected) {
                campaignsController.refresh();
            }
        });
        eventsTab.selectedProperty().addListener((observable, previous, selected) -> {
            if (selected) {
                eventsController.refresh();
            }
        });
    }

    private void configureLookup(Tab tab, AdminLookupController controller, LookupCatalog catalog) {
        controller.configure(catalog);
        tab.selectedProperty().addListener((observable, previous, selected) -> {
            if (selected) {
                controller.refresh();
            }
        });
    }

    @FXML
    private void logOut() {
        sceneManager.setCurrentUser(null);
        try {
            sceneManager.showWelcome();
        } catch (IOException exception) {
            LOGGER.log(Level.WARNING, "Could not open the welcome page.", exception);
            navigationMessage.setText("You are signed out. The welcome page could not be opened.");
            navigationMessage.setVisible(true);
            navigationMessage.setManaged(true);
        }
    }
}
