package com.scmeo.ml;

import com.scmeo.domain.ValidationException;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import weka.classifiers.Classifier;
import weka.classifiers.trees.RandomForest;
import weka.core.*;

public class WekaRiskModelService implements SupervisedModel<EquipmentFeatures, PredictionRecord> {
    private static final List<String> RISK_CLASSES = List.of("LOW", "MEDIUM", "HIGH");

    private Classifier classifier;
    private Instances header;
    private String modelVersion = "untrained";

    public List<LabeledSample<EquipmentFeatures, String>> loadCsv(Path csvPath) {
        List<LabeledSample<EquipmentFeatures, String>> rows = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(csvPath)) {
            String line = br.readLine(); // header
            if (line == null) throw new ValidationException("Empty CSV dataset");
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] parts = line.split(",");
                if (parts.length < 7) {
                    throw new ValidationException("Invalid CSV row: " + line);
                }
                EquipmentFeatures f = new EquipmentFeatures(
                    Double.parseDouble(parts[1].trim()),
                    Double.parseDouble(parts[2].trim()),
                    Double.parseDouble(parts[3].trim()),
                    Double.parseDouble(parts[4].trim()),
                    Double.parseDouble(parts[5].trim())
                );
                String label = parts[6].trim().toUpperCase(Locale.ROOT);
                if (!RISK_CLASSES.contains(label)) {
                    throw new ValidationException("Unsupported risk label: " + label);
                }
                rows.add(new LabeledSample<>(f, label));
            }
            return rows;
        } catch (IOException | NumberFormatException e) {
            throw new ValidationException("Failed to load CSV: " + e.getMessage());
        }
    }

    @Override
    public EvaluationMetrics trainAndEvaluate(
        List<LabeledSample<EquipmentFeatures, String>> samples,
        double trainRatio,
        long seed
    ) {
        DatasetSplit<LabeledSample<EquipmentFeatures, String>> split = DatasetSplit.split(samples, trainRatio, seed);
        this.header = buildHeader();

        Instances trainSet = toInstances(split.train());
        Instances testSet = toInstances(split.test());

        try {
            RandomForest rf = new RandomForest();
            rf.setNumIterations(80);
            rf.setSeed((int) seed);
            rf.buildClassifier(trainSet); // Fit STRICTEMENT sur trainSet

            int correct = 0;
            int[][] cm = new int[RISK_CLASSES.size()][RISK_CLASSES.size()];

            for (int i = 0; i < testSet.numInstances(); i++) {
                Instance inst = testSet.instance(i);
                int actualIdx = (int) inst.classValue();
                int predIdx = (int) rf.classifyInstance(inst);
                cm[actualIdx][predIdx]++;
                if (actualIdx == predIdx) correct++;
            }

            double accuracy = (double) correct / testSet.numInstances();
            double macroF1 = computeMacroF1(cm);

            this.classifier = rf;
            this.modelVersion = "RF-WEKA-" + Instant.now().toEpochMilli();

            String summary = "Accuracy=" + String.format(Locale.US, "%.3f", accuracy)
                + ", MacroF1=" + String.format(Locale.US, "%.3f", macroF1);
            return new EvaluationMetrics(accuracy, macroF1, trainSet.numInstances(), testSet.numInstances(), summary);
        } catch (Exception e) {
            throw new ValidationException("ML training failed: " + e.getMessage());
        }
    }

    @Override
    public PredictionRecord predict(EquipmentFeatures features) {
        if (!isReady()) {
            throw new ValidationException("BR-04 violated: no trained model available");
        }
        Objects.requireNonNull(features, "features must not be null");
        try {
            Instances singleDataset = new Instances(header, 1);
            Instance inst = toInstance(features, null);
            inst.setDataset(singleDataset);

            double[] dist = classifier.distributionForInstance(inst);
            int bestIdx = 0;
            for (int i = 1; i < dist.length; i++) {
                if (dist[i] > dist[bestIdx]) bestIdx = i;
            }
            return new PredictionRecord(
                "PR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                Instant.now(),
                "N/A",
                modelVersion,
                RISK_CLASSES.get(bestIdx),
                dist[bestIdx],
                features
            );
        } catch (Exception e) {
            throw new ValidationException("Prediction failed: " + e.getMessage());
        }
    }

    public PredictionRecord predictForEquipment(String equipmentCode, EquipmentFeatures features) {
        PredictionRecord base = predict(features);
        return new PredictionRecord(
            base.id(), base.predictedAt(), equipmentCode, base.modelVersion(),
            base.predictedRisk(), base.confidence(), base.features()
        );
    }

    @Override
    public void saveModel(Path targetPath) {
        if (!isReady()) throw new ValidationException("Cannot save untrained model");
        try {
            SerializationHelper.write(targetPath.toString(), classifier);
        } catch (Exception e) {
            throw new ValidationException("Failed to save model: " + e.getMessage());
        }
    }

    @Override
    public void loadModel(Path sourcePath) {
        try {
            this.header = buildHeader();
            this.classifier = (Classifier) SerializationHelper.read(sourcePath.toString());
            this.modelVersion = "LOADED-" + sourcePath.getFileName();
        } catch (Exception e) {
            throw new ValidationException("Failed to load model: " + e.getMessage());
        }
    }

    @Override
    public String getModelVersion() { return modelVersion; }

    @Override
    public boolean isReady() { return classifier != null && header != null; }

    private Instances buildHeader() {
        ArrayList<Attribute> attrs = new ArrayList<>();
        attrs.add(new Attribute("age_months"));
        attrs.add(new Attribute("prev_failures"));
        attrs.add(new Attribute("avg_power_kw"));
        attrs.add(new Attribute("temp_delta"));
        attrs.add(new Attribute("zone_criticality"));
        attrs.add(new Attribute("risk_class", RISK_CLASSES));
        Instances dataset = new Instances("EquipmentRisk", attrs, 0);
        dataset.setClassIndex(attrs.size() - 1);
        return dataset;
    }

    private Instances toInstances(List<LabeledSample<EquipmentFeatures, String>> rows) {
        Instances dataset = new Instances(header, rows.size());
        for (LabeledSample<EquipmentFeatures, String> row : rows) {
            Instance inst = toInstance(row.features(), row.label());
            inst.setDataset(dataset);
            dataset.add(inst);
        }
        return dataset;
    }

    private Instance toInstance(EquipmentFeatures f, String label) {
        double[] values = new double[header.numAttributes()];
        values[0] = f.ageMonths();
        values[1] = f.prevFailures();
        values[2] = f.avgPowerKw();
        values[3] = f.tempDelta();
        values[4] = f.zoneCriticality();
        if (label != null) {
            values[5] = RISK_CLASSES.indexOf(label);
        } else {
            values[5] = Utils.missingValue();
        }
        return new DenseInstance(1.0, values);
    }

    private double computeMacroF1(int[][] cm) {
        int n = RISK_CLASSES.size();
        double sumF1 = 0.0;
        for (int c = 0; c < n; c++) {
            int tp = cm[c][c];
            int fp = 0;
            int fn = 0;
            for (int r = 0; r < n; r++) {
                if (r != c) fp += cm[r][c];
            }
            for (int k = 0; k < n; k++) {
                if (k != c) fn += cm[c][k];
            }
            double denom = 2.0 * tp + fp + fn;
            sumF1 += denom == 0.0 ? 0.0 : (2.0 * tp) / denom;
        }
        return sumF1 / n;
    }
}
