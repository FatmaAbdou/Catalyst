package org.catalyst.model.volunteer;

/** Recognizes a volunteer's contribution with a personal message. */
public final class AppreciationCertificate extends Certificate {
    private final String message;

    public AppreciationCertificate(String volunteerName, String message) {
        super(volunteerName);
        this.message = message;
    }

    public String getTitle() {
        return "Certificate of Appreciation";
    }

    @Override
    protected String buildTitle() {
        return getTitle();
    }

    @Override
    protected String buildBody() {
        return getMessage();
    }

    private String getMessage() {
        return message;
    }
}
