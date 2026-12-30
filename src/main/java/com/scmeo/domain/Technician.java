// Technician.java
package com.scmeo.domain;

import java.util.Objects;

public class Technician implements Identifiable<String> {
    private final String id;
    private final String name;
    private final int maxActiveTickets;
    private int activeTicketCount;

    public Technician(String id, String name, int maxActiveTickets) {
        if (maxActiveTickets <= 0) {
            throw new ValidationException("maxActiveTickets must be > 0");
        }
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.maxActiveTickets = maxActiveTickets;
    }

    @Override
    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getActiveTicketCount() {
        return activeTicketCount;
    }

    public boolean hasCapacity() {
        return activeTicketCount < maxActiveTickets;
    }

    public void incrementLoad() {
        if (!hasCapacity()) {
            throw new CapacityExceededException("Technician capacity reached: " + name);
        }
        activeTicketCount++;
    }

    public void decrementLoad() {
        if (activeTicketCount > 0) {
            activeTicketCount--;
        }
    }
}
