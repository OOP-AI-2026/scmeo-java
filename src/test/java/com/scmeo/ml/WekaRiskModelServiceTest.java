package com.scmeo.ml;

import com.scmeo.domain.ValidationException;
import com.scmeo.repository.DatabaseInitializer;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class WekaRiskModelServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldRejectPredictionBeforeTrainingAndPersistHistoryAfter() {
        WekaRiskModelService model = new WekaRiskModelService();
        EquipmentFeatures sample = new EquipmentFeatures(50, 5, 11.0, 17.0, 3);

        assertThrows(ValidationException.class, () -> model.predict(sample));

        List<LabeledSample<EquipmentFeatures, String>> rows = model.loadCsv(Path.of("data/sample_equipment_telemetry.csv"));
        EvaluationMetrics metrics = model.trainAndEvaluate(rows, 0.75, 42L);

        assertTrue(metrics.trainSize() > 0 && metrics.testSize() > 0);
        assertTrue(metrics.accuracy() >= 0.0 && metrics.accuracy() <= 1.0);

        PredictionRecord record = model.predictForEquipment("RACK-A3", sample);
        SqlitePredictionRepository repo = new SqlitePredictionRepository(
            new DatabaseInitializer("jdbc:sqlite:" + tempDir.resolve("ml_test.db"))
        );
        repo.save(record);

        assertEquals(1, repo.findAll().size());
        assertEquals(model.getModelVersion(), repo.findAll().get(0).modelVersion());
    }
}
