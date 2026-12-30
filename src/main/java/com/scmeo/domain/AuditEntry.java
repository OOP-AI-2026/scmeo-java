// AuditEntry.java
package com.scmeo.domain;

import java.time.Instant;
import java.util.Objects;

public record AuditEntry(
    Instant timestamp,
    String actor,
    TicketStatus fromStatus,
    TicketStatus toStatus,
    String reason
) {
    public AuditEntry {
        Objects.requireNonNull(timestamp, "timestamp must not be null");
        Objects.requireNonNull(actor, "actor must not be null");
        Objects.requireNonNull(toStatus, "toStatus must not be null");
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("Audit reason must not be blank");
        }
    }
}
