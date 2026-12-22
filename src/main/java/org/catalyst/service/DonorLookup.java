// DonorLookup.java
package org.catalyst.service;

import org.catalyst.model.user.Donor;

import java.sql.SQLException;
import java.util.Optional;

public interface DonorLookup {
    /** The donor id is the donor's email address. */
    Optional<Donor> findById(String id) throws SQLException;
}