package com.scmeo.ui;

import com.scmeo.domain.MaintenanceTicket;

public record TicketViewRow(
    String id,
    String equipmentCode,
    String title,
    String priority,
    String status,
    String technician,
    int auditCount
) {
    static TicketViewRow from(MaintenanceTicket t) {
        String techName = t.getAssignedTechnician() != null ? t.getAssignedTechnician().getName() : "-";
        return new TicketViewRow(
            t.getId(),
            t.getEquipment().getCode(),
            t.getTitle(),
            t.getPriority().name(),
            t.getStatus().name(),
            techName,
            t.getAuditHistory().size()
        );
    }
}
