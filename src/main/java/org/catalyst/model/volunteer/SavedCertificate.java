package org.catalyst.model.volunteer;

import java.time.LocalDateTime;

public record SavedCertificate(
        int id,
        String type,
        String title,
        String content,
        LocalDateTime issuedAt) {
}
