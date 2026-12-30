package com.scmeo.ml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public record DatasetSplit<T>(List<T> train, List<T> test) {
    public static <T> DatasetSplit<T> split(List<T> data, double trainRatio, long seed) {
        if (data == null || data.size() < 4) {
            throw new IllegalArgumentException("Dataset must contain at least 4 samples");
        }
        if (trainRatio <= 0.0 || trainRatio >= 1.0) {
            throw new IllegalArgumentException("trainRatio must be between 0 and 1");
        }
        List<T> copy = new ArrayList<>(data);
        Collections.shuffle(copy, new Random(seed));
        int trainSize = Math.max(1, (int) Math.round(copy.size() * trainRatio));
        trainSize = Math.min(trainSize, copy.size() - 1);
        return new DatasetSplit<>(
            List.copyOf(copy.subList(0, trainSize)),
            List.copyOf(copy.subList(trainSize, copy.size()))
        );
    }
}
