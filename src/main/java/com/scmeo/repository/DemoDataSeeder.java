package com.scmeo.repository;

import com.scmeo.domain.*;
import com.scmeo.ml.*;
import com.scmeo.service.TicketService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

public final class DemoDataSeeder {
    private DemoDataSeeder() {}

    public static void main(String[] args) throws Exception {
        Path dataDir = Path.of("data");
        Files.createDirectories(dataDir);

        DatabaseInitializer db = new DatabaseInitializer("jdbc:sqlite:" + dataDir.resolve("scmeo.db"));
        TicketRepository ticketRepo = new SqliteTicketRepository(db);
        TicketService ticketService = new TicketService(ticketRepo);
        PredictionRepository predRepo = new SqlitePredictionRepository(db);

        if (!ticketRepo.findAll().isEmpty()) {
            System.out.println("Seed ignoré : data/scmeo.db contient déjà des tickets.");
            return;
        }

        Technician youssef = new Technician("TECH-1", "Youssef", 3);
        Technician nadia = new Technician("TECH-2", "Nadia", 2);

        // 1. Ticket RESOLVED (cycle complet)
        Equipment rackA1 = new ServerRack("EQ-A1", Instant.now(), "RACK-A1", true, 24, 6.2);
        MaintenanceTicket t1 = ticketService.reportTicket(rackA1, "Surchauffe alimentation", Priority.LOW, "student-01");
        ticketService.transitionTicket(t1.getId(), TicketEvent.TRIAGE, null, "manager", "Confirmé");
        ticketService.assignAndTransition(t1.getId(), youssef, "manager", "Affectation RACK-A1");
        ticketService.transitionTicket(t1.getId(), TicketEvent.START_WORK, null, "youssef", "Inspection");
        ticketService.transitionTicket(t1.getId(), TicketEvent.RESOLVE, "Bloc PSU remplacé", "youssef", "Résolu");

        // 2. Ticket IN_PROGRESS
        Equipment rackB2 = new ServerRack("EQ-B2", Instant.now(), "RACK-B2", true, 48, 10.4);
        MaintenanceTicket t2 = ticketService.reportTicket(rackB2, "Chute débit refroidissement", Priority.HIGH, "staff-02");
        ticketService.transitionTicket(t2.getId(), TicketEvent.TRIAGE, null, "manager", "Priorité critique");
        ticketService.assignAndTransition(t2.getId(), nadia, "manager", "Affectation RACK-B2");
        ticketService.transitionTicket(t2.getId(), TicketEvent.START_WORK, null, "nadia", "Vérification capteurs");

        // 3. Ticket NEW (prêt pour démo de triage en direct)
        Equipment rackC1 = new ServerRack("EQ-C1", Instant.now(), "RACK-C1", false, 14, 3.1);
        ticketService.reportTicket(rackC1, "Bruit ventilateur secondaire", Priority.MEDIUM, "student-09");

        // 4. Prédictions ML initiales si le CSV d'exemple est présent
        Path csv = dataDir.resolve("sample_equipment_telemetry.csv");
        if (Files.exists(csv)) {
            WekaRiskModelService ml = new WekaRiskModelService();
            List<LabeledSample<EquipmentFeatures, String>> rows = ml.loadCsv(csv);
            ml.trainAndEvaluate(rows, 0.8, 42L);

            predRepo.save(ml.predictForEquipment("RACK-A1", new EquipmentFeatures(24, 1, 6.2, 7.5, 3)));
            predRepo.save(ml.predictForEquipment("RACK-B2", new EquipmentFeatures(48, 5, 10.4, 16.2, 3)));
        }

        System.out.println("Seed terminé : tickets et prédictions insérés dans data/scmeo.db.");
    }
}
