package com.scmeo.ml;

import java.util.List;

public interface PredictionRepository {
    PredictionRecord save(PredictionRecord record);
    List<PredictionRecord> findAll();
}
