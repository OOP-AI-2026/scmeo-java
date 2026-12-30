// Equipment.java
package com.scmeo.domain;

import java.time.Instant;
import java.util.Objects;

public abstract class Equipment extends BaseEntity<String> {
    private final String code;
    private final boolean critical;
    private final int ageMonths;

    protected Equipment(String id, Instant createdAt, String code, boolean critical, int ageMonths) {
        super(id, createdAt);
        this.code = Objects.requireNonNull(code, "code must not be null");
        this.critical = critical;
        this.ageMonths = Math.max(0, ageMonths);
    }

    public String getCode() {
        return code;
    }

    public boolean isCritical() {
        return critical;
    }

    public int getAgeMonths() {
        return ageMonths;
    }

    public double calculateEnergyScore() {
        return ageMonths * (critical ? 1.5 : 1.0);
    }

    public double calculateEnergyScore(double loadFactor) {
        return calculateEnergyScore() * loadFactor;
    }

    public abstract double estimateMaintenanceCost();
}
