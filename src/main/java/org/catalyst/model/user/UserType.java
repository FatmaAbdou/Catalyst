package org.catalyst.model.user;

/** Account roles represented in the class diagram and database. */
public enum UserType {
    DONOR,
    VOLUNTEER,
    DONATION_OFFICER,
    VOLUNTEER_COORDINATOR,
    EVENT_ORGANIZER,
    BENEFICIARY_OFFICER,
    ADMINISTRATOR;

    public boolean isStaff() {
        return this != DONOR && this != VOLUNTEER;
    }

    public String displayName() {
        return switch (this) {
            case DONOR -> "Donor";
            case VOLUNTEER -> "Volunteer";
            case DONATION_OFFICER -> "Donation Officer";
            case VOLUNTEER_COORDINATOR -> "Volunteer Coordinator";
            case EVENT_ORGANIZER -> "Event Organizer";
            case BENEFICIARY_OFFICER -> "Beneficiary Officer";
            case ADMINISTRATOR -> "Administrator";
        };
    }

    @Override
    public String toString() {
        return name().charAt(0) + name().substring(1).toLowerCase();
    }
}
