package org.catalyst.model.user;

/** Account information displayed to administrators. */
public record AccountSummary(int id, String name, String email, String contactInfo,
                             UserType role, boolean active) {
}
