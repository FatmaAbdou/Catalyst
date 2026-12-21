package org.catalyst.service;

import org.catalyst.model.user.AccountDetails;
import org.catalyst.model.user.User;
import org.catalyst.model.user.UserFactory;
import org.catalyst.model.user.UserType;
import org.catalyst.repo.UserRepository;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.Optional;

/** Validates sign-up data and coordinates the account factory, hasher, and repository. */
public final class AuthService {
    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final String dummyPasswordHash;

    public AuthService(UserRepository userRepository, PasswordHasher passwordHasher) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.dummyPasswordHash = passwordHasher.hash("catalyst-dummy-password".toCharArray());
    }

    public void signUp(
            String name,
            String email,
            String contactInfo,
            UserFactory userFactory,
            String organization,
            char[] password) throws SQLException {
        try {
            UserType role = userFactory == null ? null : userFactory.getUserType();
            if (role == null || role.isStaff()) {
                throw new IllegalArgumentException("Choose a public account type.");
            }
            AccountDetails details = new AccountDetails(name, email, contactInfo);
            String cleanOrganization = organization == null ? "" : organization.trim();
            if (cleanOrganization.length() > 200) {
                throw new IllegalArgumentException("Organization name must be 200 characters or fewer.");
            }
            User user = UserFactory.forType(role).createUser(
                    details.name(), details.email(), details.contactInfo(), cleanOrganization);
            userRepository.create(user, hashNewPassword(passwordHasher, password));
        } finally {
            if (password != null) {
                Arrays.fill(password, '\0');
            }
        }
    }

    static String hashNewPassword(PasswordHasher hasher, char[] password) {
        if (password == null || password.length < 10 || password.length > 128) {
            throw new IllegalArgumentException("The password must be between 10 and 128 characters.");
        }
        return hasher.hash(password);
    }

    public Optional<User> logIn(String email, char[] password) throws SQLException {
        try {
            if (email == null || email.isBlank() || password == null || password.length == 0) {
                return Optional.empty();
            }
            return userRepository.authenticate(
                    email.trim(), password, passwordHasher, dummyPasswordHash);
        } finally {
            if (password != null) {
                Arrays.fill(password, '\0');
            }
        }
    }
}
