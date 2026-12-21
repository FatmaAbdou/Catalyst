package org.catalyst.model.user;

import org.catalyst.model.beneficiary.BeneficiaryOfficerFactory;

/** Base creator in the Factory Method pattern. */
public abstract class UserFactory {
    public static UserFactory forType(UserType type) {
        return switch (type) {
            case DONOR -> new DonorFactory();
            case VOLUNTEER -> new VolunteerFactory();
            case DONATION_OFFICER -> new DonationOfficerFactory();
            case VOLUNTEER_COORDINATOR -> new VolunteerCoordinatorFactory();
            case EVENT_ORGANIZER -> new EventOrganizerFactory();
            case BENEFICIARY_OFFICER -> new BeneficiaryOfficerFactory();
            case ADMINISTRATOR -> new AdministratorFactory();
        };
    }

    public abstract User createUser(
            String name, String email, String contactInfo, String organization);

    public abstract UserType getUserType();
}
