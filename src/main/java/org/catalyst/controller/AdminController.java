package org.catalyst.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.catalyst.view.SceneManager;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class AdminController {
    private static final Logger LOGGER = Logger.getLogger(AdminController.class.getName());

    private final SceneManager sceneManager;

    @FXML private Label navigationMessage;

    public AdminController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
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
