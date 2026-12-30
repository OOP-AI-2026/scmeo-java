package com.scmeo.service;

import com.scmeo.domain.*;
import com.scmeo.repository.TicketRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class TicketService {
    private final TicketRepository repository;

    public TicketService(TicketRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
    }

    public MaintenanceTicket reportTicket(Equipment equipment, String title, Priority priority, String actor) {
        String id = "TK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        MaintenanceTicket ticket = new MaintenanceTicket(id, Instant.now(), equipment, title, priority);
        ticket.addAuditEntry(new AuditEntry(
            Instant.now(),
            actor != null && !actor.isBlank() ? actor : "REPORTER",
            TicketStatus.NEW,
            TicketStatus.NEW,
            "Reported via TicketService"
        ));
        return repository.save(ticket);
    }

    public MaintenanceTicket assignAndTransition(
        String ticketId,
        Technician technician,
        String actor,
        String reason
    ) {
        MaintenanceTicket ticket = requireTicket(ticketId);
        if (!technician.hasCapacity()) {
            throw new CapacityExceededException("BR-01 violated: technician capacity full");
        }
        ticket.assignTechnician(technician);
        ticket.transition(TicketEvent.ASSIGN, actor, reason);
        return repository.save(ticket);
    }

    public MaintenanceTicket transitionTicket(
        String ticketId,
        TicketEvent event,
        String diagnosticNotes,
        String actor,
        String reason
    ) {
        MaintenanceTicket ticket = requireTicket(ticketId);
        if (diagnosticNotes != null && !diagnosticNotes.isBlank()) {
            ticket.setDiagnosticNotes(diagnosticNotes);
        }
        ticket.transition(event, actor, reason);
        return repository.save(ticket);
    }

    public List<MaintenanceTicket> listTickets() {
        return repository.findAll();
    }

    public List<MaintenanceTicket> filterTickets(TicketStatus status, Priority minPriority) {
        return repository.findByFilter(status, minPriority);
    }

    public List<MaintenanceTicket> searchTickets(String keyword) {
        return repository.searchByKeyword(keyword);
    }

    public boolean deleteTicket(String ticketId) {
        return repository.deleteById(ticketId);
    }

    private MaintenanceTicket requireTicket(String ticketId) {
        return repository.findById(ticketId)
            .orElseThrow(() -> new ValidationException("Ticket not found: " + ticketId));
    }
}
