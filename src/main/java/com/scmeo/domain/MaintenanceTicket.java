// MaintenanceTicket.java
package com.scmeo.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class MaintenanceTicket extends BaseEntity<String> implements Auditable {
    private final TicketStateMachine stateMachine = new TicketStateMachine();
    private final List<AuditEntry> auditTrail = new ArrayList<>();
    private final Equipment equipment;
    private String title;
    private Priority priority;
    private TicketStatus status = TicketStatus.NEW;
    private Technician assignedTechnician;
    private String diagnosticNotes;

    public MaintenanceTicket(String id, Instant createdAt, Equipment equipment, String title, Priority priority) {
        super(id, createdAt);
        this.equipment = Objects.requireNonNull(equipment, "equipment must not be null");
        if (title == null || title.isBlank()) {
            throw new ValidationException("Title required");
        }
        this.title = title;
        Priority requested = Objects.requireNonNull(priority, "priority must not be null");
        this.priority = equipment.isCritical() && requested.ordinal() < Priority.HIGH.ordinal()
            ? Priority.HIGH
            : requested;
        addAuditEntry(new AuditEntry(createdAt, "SYSTEM", TicketStatus.NEW, TicketStatus.NEW, "Ticket created"));
    }

    public Equipment getEquipment() {
        return equipment;
    }

    public String getTitle() {
        return title;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Priority getPriority() {
        return priority;
    }

    public Technician getAssignedTechnician() {
        return assignedTechnician;
    }

    public String getDiagnosticNotes() {
        return diagnosticNotes;
    }

    public void assignTechnician(Technician technician) {
        this.assignedTechnician = Objects.requireNonNull(technician, "technician must not be null");
    }

    public void setDiagnosticNotes(String diagnosticNotes) {
        this.diagnosticNotes = diagnosticNotes;
    }

    public void transition(TicketEvent event, String actor, String reason) {
        TicketStatus previous = this.status;
        TicketStatus next = stateMachine.validateAndTransition(this, event, actor, reason);
        this.status = next;
        addAuditEntry(new AuditEntry(Instant.now(), actor, previous, next, reason));
    }

        public void restoreStateAndAudit(TicketStatus restoredStatus, List<AuditEntry> entries) {
        this.status = Objects.requireNonNull(restoredStatus, "restoredStatus must not be null");
        this.auditTrail.clear();
        this.auditTrail.addAll(Objects.requireNonNull(entries, "entries must not be null"));
    }

    void releaseTechnicianLoad() {
        if (assignedTechnician != null) {
            assignedTechnician.decrementLoad();
        }
    }

    @Override
    public void addAuditEntry(AuditEntry entry) {
        auditTrail.add(Objects.requireNonNull(entry, "entry must not be null"));
    }

    @Override
    public List<AuditEntry> getAuditHistory() {
        return Collections.unmodifiableList(auditTrail);
    }
}
