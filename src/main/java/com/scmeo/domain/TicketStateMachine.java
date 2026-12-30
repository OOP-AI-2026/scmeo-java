// TicketStateMachine.java
package com.scmeo.domain;

public final class TicketStateMachine {
    public TicketStatus validateAndTransition(
        MaintenanceTicket ticket,
        TicketEvent event,
        String actor,
        String reason
    ) {
        TicketStatus current = ticket.getStatus();
        return switch (current) {
            case NEW -> switch (event) {
                case TRIAGE -> TicketStatus.TRIAGED;
                case CANCEL -> requireReason(reason, TicketStatus.CANCELLED);
                default -> reject(current, event);
            };
            case TRIAGED -> switch (event) {
                case ASSIGN -> {
                    Technician tech = requireTechnician(ticket);
                    if (!tech.hasCapacity()) {
                        throw new CapacityExceededException("No capacity for " + tech.getName());
                    }
                    yield TicketStatus.ASSIGNED;
                }
                case CANCEL -> requireReason(reason, TicketStatus.CANCELLED);
                default -> reject(current, event);
            };
            case ASSIGNED -> switch (event) {
                case START_WORK -> {
                    Technician tech = requireTechnician(ticket);
                    tech.incrementLoad();
                    yield TicketStatus.IN_PROGRESS;
                }
                case CANCEL -> requireReason(reason, TicketStatus.CANCELLED);
                default -> reject(current, event);
            };
            case IN_PROGRESS -> switch (event) {
                case BLOCK -> requireReason(reason, TicketStatus.BLOCKED);
                case RESOLVE -> {
                    if (ticket.getDiagnosticNotes() == null || ticket.getDiagnosticNotes().isBlank()) {
                        throw new ValidationException("Diagnostic notes required to resolve ticket");
                    }
                    ticket.releaseTechnicianLoad();
                    yield TicketStatus.RESOLVED;
                }
                default -> reject(current, event);
            };
            case BLOCKED -> switch (event) {
                case UNBLOCK -> TicketStatus.IN_PROGRESS;
                case CANCEL -> {
                    ticket.releaseTechnicianLoad();
                    yield TicketStatus.CANCELLED;
                }
                default -> reject(current, event);
            };
            case RESOLVED -> switch (event) {
                case CLOSE -> TicketStatus.CLOSED;
                case START_WORK -> TicketStatus.IN_PROGRESS;
                default -> reject(current, event);
            };
            case CLOSED, CANCELLED -> reject(current, event);
        };
    }

    private Technician requireTechnician(MaintenanceTicket ticket) {
        if (ticket.getAssignedTechnician() == null) {
            throw new ValidationException("Technician must be assigned first");
        }
        return ticket.getAssignedTechnician();
    }

    private TicketStatus requireReason(String reason, TicketStatus target) {
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("Reason required");
        }
        return target;
    }

    private TicketStatus reject(TicketStatus current, TicketEvent event) {
        throw new InvalidStateTransitionException("Forbidden transition: " + current + " + " + event);
    }
}
