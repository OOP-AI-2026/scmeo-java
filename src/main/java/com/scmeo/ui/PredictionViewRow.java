package com.scmeo.ui;

import com.scmeo.ml.PredictionRecord;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public record PredictionViewRow(
    String id,
    String timestamp,
    String equipmentCode,
    String modelVersion,
    String predictedRisk,
    String confidence
) {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.systemDefault());

    static PredictionViewRow from(PredictionRecord r) {
        return new PredictionViewRow(
            r.id(),
            FMT.format(r.predictedAt()),
            r.equipmentCode(),
            r.modelVersion(),
            r.predictedRisk(),
            String.format(Locale.US, "%.1f%%", r.confidence() * 100.0)
        );
    }
}
