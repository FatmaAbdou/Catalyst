package org.catalyst.view;

import javafx.scene.web.WebView;
import org.catalyst.model.volunteer.Document;

/** Adapts certificate documents to JavaFX's HTML preview component. */
public final class CertificateDocumentAdapter {
    private final WebView webView;

    public CertificateDocumentAdapter(WebView webView) {
        this.webView = webView;
    }

    public void preview(Document document) {
        if (document == null) {
            webView.getEngine().loadContent("");
            return;
        }
        webView.getEngine().loadContent(document.content(), "text/html");
    }
}
