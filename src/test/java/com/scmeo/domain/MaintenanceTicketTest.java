package com.scmeo.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class MaintenanceTicketTest {

    @Test
    void shouldRejectTransitionFromClosedToInProgress() {
        Equipment rack = new ServerRack("EQ-1", Instant.now(), "RACK-A1", true, 24, 6.0);
        Technician tech = new Technician("T-1", "Youssef", 3);
        MaintenanceTicket ticket = new MaintenanceTicket("TK-1", Instant.now(), rack, "PSU overheat", Priority.LOW);

        assertEquals(Priority.HIGH, ticket.getPriority());
        ticket.transition(TicketEvent.TRIAGE, "mgr", "Confirmed");
        ticket.assignTechnician(tech);
        ticket.transition(TicketEvent.ASSIGN, "mgr", "Assigned to Youssef");
        ticket.transition(TicketEvent.START_WORK, "tech", "Inspecting");
        ticket.setDiagnosticNotes("Replaced PSU");
        ticket.transition(TicketEvent.RESOLVE, "tech", "Fixed");
        ticket.transition(TicketEvent.CLOSE, "mgr", "Verified");

        assertThrows(
            InvalidStateTransitionException.class,
            () -> ticket.transition(TicketEvent.START_WORK, "tech", "Reopen")
        );
    }

    @Test
    void shouldRequireDiagnosticNotesBeforeResolve() {
        Equipment rack = new ServerRack("EQ-2", Instant.now(), "RACK-A2", false, 12, 3.0);
        Technician tech = new Technician("T-2", "Salma", 2);
        MaintenanceTicket ticket = new MaintenanceTicket("TK-2", Instant.now(), rack, "Fan noise", Priority.MEDIUM);

        ticket.transition(TicketEvent.TRIAGE, "mgr", "Confirmed");
        ticket.assignTechnician(tech);
        ticket.transition(TicketEvent.ASSIGN, "mgr", "Assigned");
        ticket.transition(TicketEvent.START_WORK, "tech", "Started");

        assertThrows(
            ValidationException.class,
            () -> ticket.transition(TicketEvent.RESOLVE, "tech", "Done")
        );
    }
}
