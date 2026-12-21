package org.catalyst.model.user;

import java.util.Locale;
import java.util.regex.Pattern;

public record AccountDetails(String name, String email, String contactInfo) {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    public AccountDetails {
        name = name == null ? "" : name.trim();
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        contactInfo = contactInfo == null ? "" : contactInfo.trim();
        if (name.isBlank() || name.length() > 150) {
            throw new IllegalArgumentException("Enter a name no longer than 150 characters.");
        }
        if (email.length() > 255 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        if (contactInfo.length() > 255) {
            throw new IllegalArgumentException("Contact information must be 255 characters or fewer.");
        }
    }
}
