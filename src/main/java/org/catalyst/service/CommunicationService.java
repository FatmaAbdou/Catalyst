package org.catalyst.service;

import org.catalyst.model.communication.CommunicationStrategy;
import org.catalyst.model.communication.EmailChannel;
import org.catalyst.model.communication.Message;
import org.catalyst.model.communication.SMSChannel;
import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.communication.Recipient;
import org.catalyst.repo.CommunicationRepository;
import org.catalyst.repo.MessageLog;
import org.catalyst.repo.RecipientDirectory;

import java.sql.SQLException;
import java.util.List;

/** Coordinates message sending through the selected strategy and records the results. */
public class CommunicationService {

    private CommunicationStrategy strategy;
    private final RecipientDirectory directory;
    private final MessageLog log;
    private final CommunicationRepository repository;
    private int nextMessageId = 1;
    private int lastCommunicationId;

    public CommunicationService(RecipientDirectory directory, MessageLog log) {
        this(directory, log, new CommunicationRepository());
    }

    public CommunicationService(
            RecipientDirectory directory,
            MessageLog log,
            CommunicationRepository repository
    ) {
        if (directory == null || log == null || repository == null) {
            throw new IllegalArgumentException(
                    "Recipient directory, message log, and repository are required."
            );
        }

        this.directory = directory;
        this.log = log;
        this.repository = repository;
    }

    public void setStrategy(CommunicationStrategy strategy) {
        this.strategy = strategy;
    }

    public CommunicationStrategy getStrategy() {
        return strategy;
    }

    /**
     * Returns the database ID of the last single communication attempt.
     * Returns 0 when no single attempt ID is available.
     */
    public int getLastCommunicationId() {
        return lastCommunicationId;
    }

    public DeliveryResult send(Message message) {
        return send(message, null);
    }

    /** Sends a message and optionally links it to the original attempt being retried. */
    public DeliveryResult send(Message message, Integer retryOfCommunicationId) {
        if (message == null) {
            throw new IllegalArgumentException("Message cannot be null.");
        }

        lastCommunicationId = 0;

        // Public social-media publication.
        if (strategy != null && !strategy.requiresRecipient()) {
            if (!message.getRecipients().isEmpty()) {
                return new DeliveryResult(
                        "FAILED", strategy.getChannel(), null,
                        "Public posts cannot have personal recipients."
                );
            }

            DeliveryResult result = strategy.send(message);
            lastCommunicationId = recordAttempt(
                    message, result, retryOfCommunicationId
            );
            return result;
        }

        List<Recipient> recipients = message.getRecipients();

        if (recipients.isEmpty()) {
            return new DeliveryResult(
                    "FAILED", strategy == null ? "" : strategy.getChannel(),
                    null, "Select at least one recipient."
            );
        }

        int successes = 0;
        DeliveryResult lastResult = null;

        for (Recipient recipient : recipients) {
            Message individualMessage = new Message(
                    message.getId(),
                    message.getSubject(),
                    message.getBody()
            );
            individualMessage.addRecipient(recipient);

            CommunicationStrategy selected = strategy;

            if (selected == null) {
                selected = preferredStrategy(recipient);
            }

            DeliveryResult result;

            if (selected == null) {
                result = new DeliveryResult(
                        "FAILED", "", recipient,
                        "Set a preferred channel or select a strategy."
                );
            } else if (!selected.requiresRecipient()) {
                result = new DeliveryResult(
                        "FAILED", selected.getChannel(), recipient,
                        "A public channel cannot be used for personal notifications."
                );
            } else {
                result = selected.send(individualMessage);
            }

            int communicationId = recordAttempt(
                    individualMessage, result, retryOfCommunicationId
            );

            // A single-recipient send can safely be retried using this ID.
            if (recipients.size() == 1) {
                lastCommunicationId = communicationId;
            }

            if (result.isSuccess()) {
                successes++;
            }

            lastResult = result;
        }

        if (recipients.size() == 1) {
            return lastResult;
        }

        String status;

        if (successes == recipients.size()) {
            status = "SIMULATED";
        } else if (successes == 0) {
            status = "FAILED";
        } else {
            status = "PARTIAL";
        }

        String channel = strategy == null ? "PREFERRED" : strategy.getChannel();

        String error = successes == recipients.size()
                ? null
                : successes + " of " + recipients.size()
                        + " messages were simulated successfully.";

        return new DeliveryResult(status, channel, null, error);
    }

    /**
     * Finds a recipient in the directory or loads them from the database.
     */
    public Recipient findRecipientById(int recipientId) throws SQLException {
        Recipient recipient = directory.findById(recipientId);

        if (recipient != null) {
            return recipient;
        }

        for (Recipient candidate : repository.findRecipientsByRole(null)) {
            if (candidate.getId() == recipientId) {
                directory.addRecipient(candidate);
                return candidate;
            }
        }

        return null;
    }

    /** Loads recipients with the specified role from the database. */
    public List<Recipient> findRecipientsByRole(String role) throws SQLException {
        return repository.findRecipientsByRole(role);
    }

    /**
     * Retrieves communication history, optionally filtered by recipient ID.
     * Use 0 to retrieve all history.
     */
    public List<DeliveryResult> getHistory(int recipientId) throws SQLException {
        return repository.findHistory(recipientId);
    }

    public DeliveryResult sendToRecipient(
            int recipientId,
            String subject,
            String body
    ) {
        Recipient recipient;

        try {
            recipient = findRecipientById(recipientId);
        } catch (SQLException exception) {
            return new DeliveryResult(
                    "FAILED", "", null,
                    "Could not load recipient: " + exception.getMessage()
            );
        }

        if (recipient == null) {
            return new DeliveryResult(
                    "FAILED", "", null, "Recipient was not found."
            );
        }

        Message message = new Message(nextMessageId++, subject, body);
        message.addRecipient(recipient);

        return send(message);
    }

    public DeliveryResult broadcast(String role, String subject, String body) {
        if (strategy != null && !strategy.requiresRecipient()) {
            return new DeliveryResult(
                    "FAILED", strategy.getChannel(), null,
                    "Use send() with no recipients to publish on the organization's page."
            );
        }

        List<Recipient> recipients;

        try {
            recipients = findRecipientsByRole(role);
        } catch (SQLException exception) {
            return new DeliveryResult(
                    "FAILED", "", null,
                    "Could not load recipients: " + exception.getMessage()
            );
        }

        if (recipients.isEmpty()) {
            return new DeliveryResult(
                    "FAILED", "", null,
                    "No active recipients were found for this role."
            );
        }

        Message message = new Message(nextMessageId++, subject, body);

        for (Recipient recipient : recipients) {
            message.addRecipient(recipient);
        }

        return send(message);
    }

    private CommunicationStrategy preferredStrategy(Recipient recipient) {
        String channel = recipient.getPreferredChannel();

        if ("email".equalsIgnoreCase(channel)) {
            return new EmailChannel();
        }

        if ("sms".equalsIgnoreCase(channel)) {
            return new SMSChannel();
        }

        return null;
    }

    /**
     * Records one attempt in the in-memory log and database.
     *
     * @return generated database communication ID, or 0 if it was not saved
     */
    private int recordAttempt(
            Message message,
            DeliveryResult result,
            Integer retryOfCommunicationId
    ) {
        log.record(
                message,
                result.getChannel(),
                result.getStatus(),
                result.getErrorMessage()
        );

        if (result.getChannel() == null || result.getChannel().isBlank()) {
            return 0;
        }

        try {
            return repository.save(message, result, retryOfCommunicationId);
        } catch (SQLException exception) {
            System.err.println(
                    "Communication was simulated but its history could not be saved: "
                            + exception.getMessage()
            );
            return 0;
        }
    }
}
