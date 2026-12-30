// BaseEntity.java
package com.scmeo.domain;

import java.time.Instant;
import java.util.Objects;

public abstract class BaseEntity<ID> implements Identifiable<ID> {
    private final ID id;
    private final Instant createdAt;

    protected BaseEntity(ID id, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    @Override
    public ID getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BaseEntity<?> other)) return false;
        return id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
