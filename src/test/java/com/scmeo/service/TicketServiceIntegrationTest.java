package com.scmeo.service;

import com.scmeo.domain.*;
import com.scmeo.repository.DatabaseInitializer;
import com.scmeo.repository.SqliteTicketRepository;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class TicketServiceIntegrationTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldPersistTicketWorkflowAndAuditAcrossRestart() {
        String url = "jdbc:sqlite:" + tempDir.resolve("scmeo_test.db");
        DatabaseInitializer db = new DatabaseInitializer(url);
        SqliteTicketRepository repo = new SqliteTicketRepository(db);
        TicketService service = new TicketService(repo);

        Equipment rack = new ServerRack("EQ-10", Instant.now(), "RACK-B2", true, 36, 8.0);
        Technician tech = new Technician("T-10", "Nadia", 2);

        MaintenanceTicket created = service.reportTicket(rack, "Cooling drop", Priority.LOW, "student1");
        service.transitionTicket(created.getId(), TicketEvent.TRIAGE, null, "mgr", "Triaged");
        service.assignAndTransition(created.getId(), tech, "mgr", "Assigned to Nadia");
        service.transitionTicket(created.getId(), TicketEvent.START_WORK, null, "tech", "Working");
        service.transitionTicket(created.getId(), TicketEvent.RESOLVE, "Cleaned intake", "tech", "Resolved");

        // Nouvelle instance de repository simulant un redémarrage
        SqliteTicketRepository reopenedRepo = new SqliteTicketRepository(new DatabaseInitializer(url));
        MaintenanceTicket reloaded = reopenedRepo.findById(created.getId()).orElseThrow();

        assertEquals(TicketStatus.RESOLVED, reloaded.getStatus());
        assertEquals(Priority.HIGH, reloaded.getPriority());
        assertTrue(reloaded.getAuditHistory().size() >= 4);
    }
}
