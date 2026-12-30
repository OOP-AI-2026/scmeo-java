package com.scmeo.ml;

public record EquipmentFeatures(
    double ageMonths,
    double prevFailures,
    double avgPowerKw,
    double tempDelta,
    double zoneCriticality
) {}
