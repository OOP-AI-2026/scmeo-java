// ServerRack.java
package com.scmeo.domain;

import java.time.Instant;

public final class ServerRack extends Equipment {
    private final double avgPowerKw;

    public ServerRack(String id, Instant createdAt, String code, boolean critical, int ageMonths, double avgPowerKw) {
        super(id, createdAt, code, critical, ageMonths);
        if (avgPowerKw < 0) {
            throw new ValidationException("avgPowerKw must be >= 0");
        }
        this.avgPowerKw = avgPowerKw;
    }

    public double getAvgPowerKw() {
        return avgPowerKw;
    }

    @Override
    public double calculateEnergyScore() {
        return super.calculateEnergyScore() + avgPowerKw * 10.0;
    }

    @Override
    public double estimateMaintenanceCost() {
        return 250.0 + avgPowerKw * 45.0;
    }
}
