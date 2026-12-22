// DonationNotifier.java
package org.catalyst.service;

import org.catalyst.model.user.Donor;

public interface DonationNotifier {
    void send(Donor donor, String subject, String body);
}