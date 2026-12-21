package org.catalyst.service.admin;

import org.catalyst.model.user.User;
import org.catalyst.model.user.UserType;

/**
 * Controls access to administrative operations.
 */
public class AdminServiceProxy implements AdminService {

    private final AdminService realService;
    private final User currentUser;

    public AdminServiceProxy(AdminService realService, User currentUser) {
        this.realService = realService;
        this.currentUser = currentUser;
    }

    private void checkAuthorization() {
        if (currentUser == null ||
                currentUser.getUserType() != UserType.ADMINISTRATOR) {
            throw new SecurityException(
                    "Access denied: Administrator privileges required."
            );
        }
    }
}