package org.catalyst.model.communication;

/**
 * Recipient information loaded from the database for communication operations.
 */
public record DatabaseRecipient(
        int id,
        String name,
        String email,
        String phone,
        String preferredChannel,
        boolean optedIn
) implements Recipient {

    @Override
    public int getId() {
        return id;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getEmail() {
        return email;
    }

    @Override
    public String getPhone() {
        return phone;
    }

    @Override
    public String getSocialHandle() {
        return null;
    }

    @Override
    public String getPreferredChannel() {
        return preferredChannel;
    }

    @Override
    public boolean isOptedIn() {
        return optedIn;
    }
}