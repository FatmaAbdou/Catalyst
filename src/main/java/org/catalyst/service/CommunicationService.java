package org.catalyst.service;

import org.catalyst.model.communication.CommunicationStrategy;
import org.catalyst.model.communication.DeliveryResult;
import org.catalyst.model.communication.EmailChannel;
import org.catalyst.model.communication.Message;
import org.catalyst.model.communication.PublicPost;
import org.catalyst.model.communication.Recipient;
import org.catalyst.model.communication.SMSChannel;
import org.catalyst.repo.CommunicationRepository;
import org.catalyst.repo.MessageLog;
import org.catalyst.repo.RecipientDirectory;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Coordinates sending, retry eligibility, and durable communication history. */
public class CommunicationService {
    private CommunicationStrategy strategy;
    private final RecipientDirectory directory;
    private final MessageLog log;
    private final CommunicationRepository repository;
    private int nextMessageId = 1;
    private int lastCommunicationId;
    /** Recipient user ID -> latest failed attempt ID for the current broadcast. */
    private final Map<Integer, Integer> retryableBroadcastAttempts = new LinkedHashMap<>();
    private UUID activeBroadcastId;
    private int activeSenderUserId;

    public CommunicationService(RecipientDirectory directory, MessageLog log) {
        this(directory, log, new CommunicationRepository());
    }

    public CommunicationService(RecipientDirectory directory, MessageLog log,
                                CommunicationRepository repository) {
        if (directory == null || log == null || repository == null) {
            throw new IllegalArgumentException("Recipient directory, message log, and repository are required.");
        }
        this.directory = directory;
        this.log = log;
        this.repository = repository;
    }

    public void setStrategy(CommunicationStrategy strategy) { this.strategy = strategy; }
    public CommunicationStrategy getStrategy() { return strategy; }

    /** Executes with a one-operation strategy without leaking it into later sends. */
    public synchronized DeliveryResult sendUsingStrategy(
            Message message, int senderUserId, boolean broadcastOperation,
            CommunicationStrategy selectedStrategy) {
        CommunicationStrategy previous = this.strategy;
        this.strategy = selectedStrategy;
        try {
            return send(message, senderUserId, broadcastOperation);
        } finally {
            this.strategy = previous;
        }
    }
    public int getLastCommunicationId() { return lastCommunicationId; }

    public DeliveryResult send(Message message) {
        return send(message, null, 0, message != null && message.getRecipients().size() > 1);
    }

    public DeliveryResult send(Message message, int senderUserId) {
        return send(message, null, senderUserId, message != null && message.getRecipients().size() > 1);
    }

    public DeliveryResult send(Message message, Integer retryOfCommunicationId) {
        return send(message, retryOfCommunicationId, 0,
                message != null && message.getRecipients().size() > 1);
    }

    public DeliveryResult send(Message message, Integer retryOfCommunicationId, int senderUserId) {
        return send(message, retryOfCommunicationId, senderUserId,
                message != null && message.getRecipients().size() > 1);
    }

    /** Explicitly marks role broadcasts, including broadcasts containing exactly one recipient. */
    public DeliveryResult send(Message message, int senderUserId, boolean broadcastOperation) {
        return send(message, null, senderUserId, broadcastOperation);
    }

    private DeliveryResult send(Message message, Integer retryOfCommunicationId,
                                int senderUserId, boolean broadcastOperation) {
        if (message == null) throw new IllegalArgumentException("Message cannot be null.");
        if (retryOfCommunicationId != null && retryOfCommunicationId <= 0) {
            throw new IllegalArgumentException("Retry reference must be a valid communication ID.");
        }
        if (strategy != null && "DEMO".equalsIgnoreCase(strategy.getChannel()) && !broadcastOperation) {
            return new DeliveryResult("FAILED", strategy.getChannel(), null,
                    "The Demo channel is available only for role broadcasts.");
        }

        lastCommunicationId = 0;
        activeSenderUserId = senderUserId;
        if (retryOfCommunicationId == null) {
            retryableBroadcastAttempts.clear();
            activeBroadcastId = broadcastOperation ? UUID.randomUUID() : null;
        }

        // Public social-media publication has no personal recipient.
        if (strategy != null && !strategy.requiresRecipient()) {
            if (!message.getRecipients().isEmpty()) {
                return new DeliveryResult("FAILED", strategy.getChannel(), null,
                        "Public posts cannot have personal recipients.");
            }
            DeliveryResult result = strategy.send(message);
            lastCommunicationId = recordAttempt(message, result, retryOfCommunicationId);
            return result;
        }

        List<Recipient> recipients = message.getRecipients();
        if (recipients.isEmpty()) {
            return new DeliveryResult("FAILED", strategy == null ? "" : strategy.getChannel(),
                    null, "Select at least one recipient.");
        }

        int successes = 0;
        DeliveryResult lastResult = null;
        for (Recipient recipient : recipients) {
            Message oneRecipientMessage = new Message(message.getId(), message.getSubject(), message.getBody());
            oneRecipientMessage.addRecipient(recipient);

            CommunicationStrategy selected = strategy == null ? preferredStrategy(recipient) : strategy;
            DeliveryResult result;
            if (selected == null) {
                result = new DeliveryResult("FAILED", "", recipient,
                        "Set a preferred channel or select a strategy.");
            } else if (!selected.requiresRecipient()) {
                result = new DeliveryResult("FAILED", selected.getChannel(), recipient,
                        "A public channel cannot be used for personal notifications.");
            } else {
                result = selected.send(oneRecipientMessage);
            }

            Integer previousAttemptId = retryOfCommunicationId;
            if (retryOfCommunicationId == null && broadcastOperation) {
                previousAttemptId = retryableBroadcastAttempts.get(recipient.getId());
            }
            int communicationId = recordAttempt(oneRecipientMessage, result, previousAttemptId);

            if (broadcastOperation) {
                if ("FAILED".equalsIgnoreCase(result.getStatus()) && communicationId > 0) {
                    retryableBroadcastAttempts.put(recipient.getId(), communicationId);
                } else {
                    // Never retry a successful delivery or a pending/non-failed attempt.
                    retryableBroadcastAttempts.remove(recipient.getId());
                }
            }

            if (recipients.size() == 1 && !broadcastOperation) lastCommunicationId = communicationId;
            if (result.isSuccess()) successes++;
            lastResult = result;
        }

        if (!broadcastOperation && recipients.size() == 1) return lastResult;

        String status = successes == recipients.size() ? "SIMULATED"
                : successes == 0 ? "FAILED" : "PARTIAL";
        String channel = strategy == null ? "PREFERRED" : strategy.getChannel();
        String detail = successes == recipients.size() ? null
                : successes + " of " + recipients.size() + " deliveries succeeded.";
        return new DeliveryResult(status, channel, null, detail);
    }

    /** Loads all active users or the active users assigned to a selected role. */
    public List<Recipient> findRecipientsByRole(String role) throws SQLException {
        return repository.findRecipientsByRole(role);
    }

    /** Retained for non-UI callers that already have a user ID. */
    public Recipient findRecipientById(int recipientId) throws SQLException {
        Recipient recipient = directory.findById(recipientId);
        if (recipient != null) return recipient;
        for (Recipient candidate : repository.findRecipientsByRole(null)) {
            if (candidate.getId() == recipientId) {
                directory.addRecipient(candidate);
                return candidate;
            }
        }
        return null;
    }

    public List<DeliveryResult> getHistory(int userId, boolean administrator) throws SQLException {
        return repository.findHistory(userId, administrator);
    }

    /** Returns the public organization feed, visible to every signed-in user. */
    public List<PublicPost> getPublicPosts() throws SQLException {
        return repository.findPublicPosts();
    }

    /** Retries only recipients whose latest attempt in this broadcast is FAILED. */
    public DeliveryResult retryFailedBroadcast(Message originalMessage, int senderUserId) {
        if (originalMessage == null || senderUserId <= 0 || retryableBroadcastAttempts.isEmpty()) {
            return new DeliveryResult("NO_RETRY", "", null,
                    "There are no failed broadcast deliveries to retry.");
        }
        Message retry = new Message(originalMessage.getId(), originalMessage.getSubject(), originalMessage.getBody());
        for (Recipient recipient : originalMessage.getRecipients()) {
            if (retryableBroadcastAttempts.containsKey(recipient.getId())) retry.addRecipient(recipient);
        }
        if (retry.getRecipients().isEmpty()) {
            return new DeliveryResult("NO_RETRY", "", null,
                    "There are no failed broadcast deliveries to retry.");
        }
        activeSenderUserId = senderUserId;
        return sendRetryBroadcast(retry);
    }

    private DeliveryResult sendRetryBroadcast(Message retry) {
        int successes = 0;
        Map<Integer, Integer> previousAttemptIds = new LinkedHashMap<>(retryableBroadcastAttempts);
        for (Recipient recipient : retry.getRecipients()) {
            Message oneRecipientMessage = new Message(retry.getId(), retry.getSubject(), retry.getBody());
            oneRecipientMessage.addRecipient(recipient);
            CommunicationStrategy selected = strategy == null ? preferredStrategy(recipient) : strategy;
            DeliveryResult result = selected == null
                    ? new DeliveryResult("FAILED", "", recipient, "No communication channel is configured.")
                    : selected.send(oneRecipientMessage);
            int savedId = recordAttempt(oneRecipientMessage, result, previousAttemptIds.get(recipient.getId()));
            if (result.isSuccess()) {
                successes++;
                retryableBroadcastAttempts.remove(recipient.getId());
            } else if ("FAILED".equalsIgnoreCase(result.getStatus()) && savedId > 0) {
                retryableBroadcastAttempts.put(recipient.getId(), savedId);
            } else {
                retryableBroadcastAttempts.remove(recipient.getId());
            }
        }
        String status = successes == retry.getRecipients().size() ? "SIMULATED"
                : successes == 0 ? "FAILED" : "PARTIAL";
        return new DeliveryResult(status, strategy == null ? "PREFERRED" : strategy.getChannel(), null,
                successes + " of " + retry.getRecipients().size() + " previously failed deliveries succeeded on retry.");
    }

    public DeliveryResult sendToRecipient(int recipientId, String subject, String body) {
        Recipient recipient;
        try {
            recipient = findRecipientById(recipientId);
        } catch (SQLException exception) {
            return new DeliveryResult("FAILED", "", null,
                    "Could not load recipient: " + exception.getMessage());
        }
        if (recipient == null) return new DeliveryResult("FAILED", "", null, "Recipient was not found.");
        Message message = new Message(nextMessageId++, subject, body);
        message.addRecipient(recipient);
        return send(message);
    }

    public DeliveryResult broadcast(String role, String subject, String body) {
        if (strategy != null && !strategy.requiresRecipient()) {
            return new DeliveryResult("FAILED", strategy.getChannel(), null,
                    "Use send() with no recipients to publish on the organization's page.");
        }
        List<Recipient> recipients;
        try {
            recipients = findRecipientsByRole(role);
        } catch (SQLException exception) {
            return new DeliveryResult("FAILED", "", null,
                    "Could not load recipients: " + exception.getMessage());
        }
        if (recipients.isEmpty()) {
            return new DeliveryResult("FAILED", "", null, "No active recipients were found for this role.");
        }
        Message message = new Message(nextMessageId++, subject, body);
        recipients.forEach(message::addRecipient);
        return send(message, 0, true);
    }

    private CommunicationStrategy preferredStrategy(Recipient recipient) {
        String channel = recipient.getPreferredChannel();
        if ("email".equalsIgnoreCase(channel)) return new EmailChannel();
        if ("sms".equalsIgnoreCase(channel)) return new SMSChannel();
        return null;
    }

    private int recordAttempt(Message message, DeliveryResult result, Integer retryOfCommunicationId) {
        log.record(message, result.getChannel(), result.getStatus(), result.getErrorMessage());
        try {
            return repository.save(message, result, retryOfCommunicationId,
                    activeSenderUserId, activeBroadcastId);
        } catch (SQLException exception) {
            throw new IllegalStateException("The communication attempt could not be saved to history. "
                    + exception.getMessage(), exception);
        }
    }
}
