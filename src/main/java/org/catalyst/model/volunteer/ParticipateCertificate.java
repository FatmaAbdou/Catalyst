package org.catalyst.model.volunteer;

/** Recognizes a volunteer's participation in a task. */
public final class ParticipateCertificate extends Certificate {
    private final String taskDescription;

    public ParticipateCertificate(String volunteerName, String taskDescription) {
        super(volunteerName);
        this.taskDescription = taskDescription;
    }

    public String getTitle() {
        return "Certificate of Participation";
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
        return "for contributing to " + taskDescription + " and supporting the community.";
    }
}
