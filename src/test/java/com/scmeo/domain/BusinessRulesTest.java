package com.scmeo.domain;

import com.scmeo.ml.EquipmentFeatures;
import com.scmeo.ml.WekaRiskModelService;
import com.scmeo.repository.DatabaseInitializer;
import com.scmeo.repository.SqliteTicketRepository;
import com.scmeo.service.TicketService;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BusinessRulesTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldRejectAssignmentWhenTechnicianCapacityIsFull_BR01() {
        String url = "jdbc:sqlite:" + tempDir.resolve("br01.db");
        TicketService service = new TicketService(new SqliteTicketRepository(new DatabaseInitializer(url)));

        Equipment rack = new ServerRack("EQ-BR1", Instant.now(), "RACK-1", false, 12, 3.0);
        MaintenanceTicket ticket = service.reportTicket(rack, "Fan failure", Priority.MEDIUM, "staff");
        service.transitionTicket(ticket.getId(), TicketEvent.TRIAGE, null, "mgr", "Triaged");

        Technician tech = new Technician("TECH-CAP", "Nadia", 1);
        tech.incrementLoad(); // capacité 1/1 atteinte

        assertThrows(
            CapacityExceededException.class,
            () -> service.assignAndTransition(ticket.getId(), tech, "mgr", "Overload attempt")
        );
    }

    @Test
    void shouldRejectPredictionBeforeModelIsTrained_BR04() {
        WekaRiskModelService model = new WekaRiskModelService();
        EquipmentFeatures features = new EquipmentFeatures(36, 4, 8.5, 13.0, 3);

        assertFalse(model.isReady());
        assertThrows(ValidationException.class, () -> model.predict(features));
    }
}
