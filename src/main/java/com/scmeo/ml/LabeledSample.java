package com.scmeo.ml;

public record LabeledSample<I, L>(I features, L label) {}
