// Auditable.java
package com.scmeo.domain;

import java.util.List;

public interface Auditable {
    void addAuditEntry(AuditEntry entry);
    List<AuditEntry> getAuditHistory();
}
