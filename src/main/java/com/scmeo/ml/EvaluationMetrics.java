package com.scmeo.ml;

public record EvaluationMetrics(
    double accuracy,
    double macroF1,
    int trainSize,
    int testSize,
    String summary
) {}
