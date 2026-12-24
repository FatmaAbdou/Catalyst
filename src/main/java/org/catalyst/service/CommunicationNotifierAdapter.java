package org.catalyst.service;

import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.communication.EmailChannel;
import org.catalyst.model.communication.Message;
import org.catalyst.model.user.Donor;
import org.catalyst.repo.DonationRepository;

import java.sql.SQLException;

/** Adapts the communication module to DonationNotifier and records each attempt. */
public final class CommunicationNotifierAdapter implements DonationNotifier {
    private final CommunicationService commService;
    private final DonationRepository repository;

    public CommunicationNotifierAdapter(CommunicationService commService, DonationRepository repository) {
        this.commService = commService;
        this.repository = repository;
    }

    @Override
    public void send(Donor donor, String subject, String body) {
        Message message = new Message(0, subject, body);
        message.addRecipient(donor);
        commService.setStrategy(new EmailChannel());
        DeliveryResult result = commService.send(message);
        try {
            repository.saveNotification(donor.getId(), subject, body, result);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not record the receipt email.", exception);
        }
        if (!result.isSuccess()) {
            throw new IllegalStateException(result.getErrorMessage());
        }
    }
}