package org.catalyst.model.volunteer;

/** Recognizes a volunteer's approved service-hours milestone. */
public final class HoursMilestoneCertificate extends Certificate {
    private final int totalHours;
    private final String milestone;

    public HoursMilestoneCertificate(String volunteerName, int totalHours, String milestone) {
        super(volunteerName);
        this.totalHours = totalHours;
        this.milestone = milestone;
    }

    public String getTitle() {
        return "Service Hours Milestone";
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
        return "for completing " + totalHours + " approved service hours and reaching "
                + milestone + ".";
    }
}
