package org.catalyst.controller;

import javafx.fxml.FXML;
import javafx.scene.control.TextArea;
import org.catalyst.view.SceneManager;

import java.io.IOException;

/** Displays an already-issued receipt; this screen never creates or sends communications. */
public final class ReceiptViewController {
    @FXML private TextArea receiptTextArea;
    private final SceneManager sceneManager;

    public ReceiptViewController(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
    }

    public void setReceiptText(String receiptText) {
        if (receiptText == null || receiptText.isBlank()) {
            throw new IllegalArgumentException("The selected receipt is unavailable.");
        }
        receiptTextArea.setText(receiptText);
        receiptTextArea.positionCaret(0);
    }

    @FXML
    private void backToCommunications() throws IOException {
        sceneManager.showCommunication();
    }
}
