package com.scmeo.repository;

import com.scmeo.domain.MaintenanceTicket;
import com.scmeo.domain.Priority;
import com.scmeo.domain.TicketStatus;
import java.util.List;

public interface TicketRepository extends Repository<MaintenanceTicket, String> {
    List<MaintenanceTicket> findByFilter(TicketStatus status);
    List<MaintenanceTicket> findByFilter(TicketStatus status, Priority minPriority);
    List<MaintenanceTicket> searchByKeyword(String keyword);
}
