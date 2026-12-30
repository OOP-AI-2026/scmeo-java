package com.scmeo.ml;

import java.time.Instant;

public record PredictionRecord(
    String id,
    Instant predictedAt,
    String equipmentCode,
    String modelVersion,
    String predictedRisk,
    double confidence,
    EquipmentFeatures features
) {}
