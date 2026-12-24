package org.catalyst.model.communication;

import java.time.LocalDateTime;

/** Represents one delivery attempt and the information needed by history views. */
public class DeliveryResult {
    private final String status;
    private final String channel;
    private final String recipient;
    private final int recipientId;
    private String timestamp;
    private final String errorMessage;
    private String direction = "";
    private int communicationId;
    private String counterparty = "";
    private String counterpartyEmail = "";
    private String sender = "";
    private String subject = "";
    private String messageBody = "";

    public DeliveryResult(String status, String channel, Recipient recipient, String errorMessage) {
        this.status = status == null ? "UNKNOWN" : status;
        this.channel = channel == null ? "" : channel;
        this.recipient = recipient == null ? "" : recipient.getName();
        this.recipientId = recipient == null ? 0 : recipient.getId();
        this.errorMessage = errorMessage;
        this.timestamp = LocalDateTime.now().toString();
    }

    public String getStatus() { return status; }
    public String getChannel() { return channel; }
    public String getRecipient() { return recipient; }
    public int getRecipientId() { return recipientId; }
    public String getTimestamp() { return timestamp; }
    public String getErrorMessage() { return errorMessage; }
    public String getDirection() { return direction; }
    public int getCommunicationId() { return communicationId; }
    public String getCounterparty() { return counterparty; }
    public String getCounterpartyEmail() { return counterpartyEmail; }
    public String getSender() { return sender; }
    public String getSubject() { return subject; }
    public String getMessageBody() { return messageBody; }

    public void setDirection(String direction) { this.direction = direction == null ? "" : direction; }
    public void setCommunicationId(int communicationId) { this.communicationId = communicationId; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
    public void setCounterparty(String counterparty) { this.counterparty = counterparty == null ? "" : counterparty; }
    public void setCounterpartyEmail(String counterpartyEmail) { this.counterpartyEmail = counterpartyEmail == null ? "" : counterpartyEmail; }
    public void setSender(String sender) { this.sender = sender == null ? "" : sender; }
    public void setSubject(String subject) { this.subject = subject == null ? "" : subject; }
    public void setMessageBody(String messageBody) { this.messageBody = messageBody == null ? "" : messageBody; }

    /** Both successful live sends and their persisted SENT representation count as success. */
    public boolean isSuccess() {
        return "SIMULATED".equalsIgnoreCase(status) || "SENT".equalsIgnoreCase(status);
    }
}
