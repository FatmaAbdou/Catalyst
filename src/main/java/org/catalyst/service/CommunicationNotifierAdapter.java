package org.catalyst.service;

import org.catalyst.model.communication.EmailChannel;
import org.catalyst.model.communication.Message;
import org.catalyst.model.user.Donor;

public final class CommunicationNotifierAdapter implements DonationNotifier {
    private final CommunicationService commService;

    public CommunicationNotifierAdapter(CommunicationService commService) {
        this.commService = commService;
    }

    @Override
    public void send(Donor donor, String subject, String body) {
        Message message = new Message(0, subject, body);
        message.addRecipient(donor);
        commService.setStrategy(new EmailChannel());
        commService.send(message);
    }
}