package com.scmeo.ml;

import java.nio.file.Path;
import java.util.List;

public interface SupervisedModel<I, O> {
    EvaluationMetrics trainAndEvaluate(List<LabeledSample<I, String>> samples, double trainRatio, long seed);
    O predict(I input);
    void saveModel(Path targetPath);
    void loadModel(Path sourcePath);
    String getModelVersion();
    boolean isReady();
}
