package com.scmeo.ui;

import com.scmeo.domain.AuditEntry;
import com.scmeo.domain.DomainException;
import com.scmeo.domain.Equipment;
import com.scmeo.domain.MaintenanceTicket;
import com.scmeo.domain.Priority;
import com.scmeo.domain.ServerRack;
import com.scmeo.domain.Technician;
import com.scmeo.domain.TicketEvent;
import com.scmeo.domain.TicketStatus;
import com.scmeo.domain.ValidationException;
import com.scmeo.ml.*;
import com.scmeo.repository.*;
import com.scmeo.service.TicketService;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import javafx.application.Application;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

public class ScmeoApp extends Application {
    private TicketService ticketService;
    private WekaRiskModelService mlService;
    private PredictionRepository predictionRepo;

    private final ObservableList<TicketViewRow> ticketRows = FXCollections.observableArrayList();
    private final ObservableList<PredictionViewRow> predictionRows = FXCollections.observableArrayList();
    private List<LabeledSample<EquipmentFeatures, String>> loadedDataset = List.of();

    private BarChart<String, Number> statusChart;
    private Label metricsLabel;
    private Label modelStatusLabel;

    @Override
    public void start(Stage stage) {
        Path dataDir = Path.of("data");
        try {
            Files.createDirectories(dataDir);
        } catch (IOException ignored) {
        }

        DatabaseInitializer db = new DatabaseInitializer("jdbc:sqlite:" + dataDir.resolve("scmeo.db"));
        TicketRepository ticketRepo = new SqliteTicketRepository(db);
        this.ticketService = new TicketService(ticketRepo);
        this.mlService = new WekaRiskModelService();
        this.predictionRepo = new SqlitePredictionRepository(db);

        TabPane tabs = new TabPane(
            buildTicketsTab(stage),
            buildMlLabTab(stage),
            buildAnalyticsTab(stage)
        );
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        refreshTickets(null, null, null);
        refreshPredictions();

        Scene scene = new Scene(tabs, 1120, 700);
        stage.setTitle("SCMEO — SmartCampus Maintenance & Energy Orchestrator");
        stage.setScene(scene);
        stage.show();
    }

    private Tab buildTicketsTab(Stage stage) {
        TextField searchField = new TextField();
        searchField.setPromptText("Recherche (ID, titre, équipement)");

        ComboBox<TicketStatus> statusFilter = new ComboBox<>();
        statusFilter.getItems().add(null);
        statusFilter.getItems().addAll(TicketStatus.values());
        statusFilter.setPromptText("Statut");

        ComboBox<Priority> priorityFilter = new ComboBox<>();
        priorityFilter.getItems().add(null);
        priorityFilter.getItems().addAll(Priority.values());
        priorityFilter.setPromptText("Priorité min");

        Button filterBtn = new Button("Filtrer");
        Button resetBtn = new Button("Réinitialiser");

        TableView<TicketViewRow> table = new TableView<>(ticketRows);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<TicketViewRow, String> colId = new TableColumn<>("ID");
        colId.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().id()));
        TableColumn<TicketViewRow, String> colEq = new TableColumn<>("Équipement");
        colEq.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().equipmentCode()));
        TableColumn<TicketViewRow, String> colTitle = new TableColumn<>("Titre");
        colTitle.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().title()));
        TableColumn<TicketViewRow, String> colPrio = new TableColumn<>("Priorité");
        colPrio.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().priority()));
        TableColumn<TicketViewRow, String> colStatus = new TableColumn<>("État");
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status()));
        TableColumn<TicketViewRow, String> colTech = new TableColumn<>("Technicien");
        colTech.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().technician()));
        TableColumn<TicketViewRow, String> colAudit = new TableColumn<>("Audit");
        colAudit.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().auditCount())));
        Collections.addAll(table.getColumns(), colId, colEq, colTitle, colPrio, colStatus, colTech, colAudit);

        TextArea auditArea = new TextArea();
        auditArea.setEditable(false);
        auditArea.setPrefHeight(130);
        auditArea.setPromptText("Historique d'audit du ticket sélectionné");

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldV, row) -> {
            if (row == null) {
                auditArea.clear();
                return;
            }
            ticketService.listTickets().stream()
                .filter(t -> t.getId().equals(row.id()))
                .findFirst()
                .ifPresent(t -> {
                    StringBuilder sb = new StringBuilder();
                    for (AuditEntry e : t.getAuditHistory()) {
                        sb.append(e.timestamp()).append(" | ").append(e.actor())
                            .append(" | ").append(e.fromStatus()).append(" -> ").append(e.toStatus())
                            .append(" | ").append(e.reason()).append("\n");
                    }
                    auditArea.setText(sb.toString());
                });
        });

        // Formulaire création
        TextField eqCodeField = new TextField("RACK-A1");
        TextField titleField = new TextField();
        titleField.setPromptText("Titre de la panne");
        CheckBox criticalBox = new CheckBox("Équipement critique");
        ComboBox<Priority> newPrioBox = new ComboBox<>(FXCollections.observableArrayList(Priority.values()));
        newPrioBox.setValue(Priority.MEDIUM);
        Button createBtn = new Button("Créer ticket");

        createBtn.setOnAction(e -> {
            try {
                if (titleField.getText().isBlank() || eqCodeField.getText().isBlank()) {
                    throw new ValidationException("Équipement et titre sont obligatoires.");
                }
                Equipment eq = new ServerRack(
                    "EQ-" + eqCodeField.getText().trim(),
                    Instant.now(),
                    eqCodeField.getText().trim(),
                    criticalBox.isSelected(),
                    24,
                    6.5
                );
                ticketService.reportTicket(eq, titleField.getText().trim(), newPrioBox.getValue(), "gui-user");
                titleField.clear();
                refreshTickets(searchField.getText(), statusFilter.getValue(), priorityFilter.getValue());
            } catch (DomainException ex) {
                AlertHelper.showError("Validation / Métier", ex.getMessage());
            }
        });

        // Actions de workflow
        TextField techNameField = new TextField("Youssef");
        TextField reasonField = new TextField("Mise à jour workflow");
        TextField diagField = new TextField("Diagnostic validé");
        ComboBox<TicketEvent> eventBox = new ComboBox<>(FXCollections.observableArrayList(TicketEvent.values()));
        eventBox.setValue(TicketEvent.TRIAGE);
        Button applyEventBtn = new Button("Appliquer transition");
        Button deleteBtn = new Button("Supprimer");

        applyEventBtn.setOnAction(e -> {
            TicketViewRow selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                AlertHelper.showError("Sélection requise", "Sélectionne un ticket.");
                return;
            }
            try {
                TicketEvent ev = eventBox.getValue();
                if (ev == TicketEvent.ASSIGN) {
                    Technician tech = new Technician("TECH-1", techNameField.getText().trim(), 3);
                    ticketService.assignAndTransition(selected.id(), tech, "manager", reasonField.getText());
                } else {
                    ticketService.transitionTicket(selected.id(), ev, diagField.getText(), "operator", reasonField.getText());
                }
                refreshTickets(searchField.getText(), statusFilter.getValue(), priorityFilter.getValue());
            } catch (DomainException ex) {
                AlertHelper.showError("Transition refusée (BR / StateMachine)", ex.getMessage());
            }
        });

        deleteBtn.setOnAction(e -> {
            TicketViewRow selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) return;
            ticketService.deleteTicket(selected.id());
            refreshTickets(searchField.getText(), statusFilter.getValue(), priorityFilter.getValue());
        });

        filterBtn.setOnAction(e -> refreshTickets(searchField.getText(), statusFilter.getValue(), priorityFilter.getValue()));
        resetBtn.setOnAction(e -> {
            searchField.clear();
            statusFilter.setValue(null);
            priorityFilter.setValue(null);
            refreshTickets(null, null, null);
        });

        HBox filterBar = new HBox(8, searchField, statusFilter, priorityFilter, filterBtn, resetBtn);
        HBox createBar = new HBox(8, new Label("Équipement:"), eqCodeField, titleField, criticalBox, newPrioBox, createBtn);
        HBox actionBar = new HBox(8, new Label("Tech:"), techNameField, eventBox, reasonField, diagField, applyEventBtn, deleteBtn);

        VBox layout = new VBox(10, filterBar, createBar, table, actionBar, auditArea);
        layout.setPadding(new Insets(12));
        return new Tab("Tickets & Workflow", layout);
    }

    private Tab buildMlLabTab(Stage stage) {
        Button importBtn = new Button("Importer CSV");
        Button trainBtn = new Button("Entraîner & Évaluer (80/20)");
        modelStatusLabel = new Label("Modèle : non entraîné");
        metricsLabel = new Label("Métriques : -");

        TextField eqField = new TextField("RACK-A3");
        TextField ageField = new TextField("48");
        TextField failField = new TextField("5");
        TextField powerField = new TextField("10.5");
        TextField tempField = new TextField("16.0");
        TextField critField = new TextField("3");
        Button predictBtn = new Button("Prédire & Enregistrer");

        importBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Sélectionner un dataset CSV");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
            File file = chooser.showOpenDialog(stage);
            if (file == null) return;
            try {
                loadedDataset = mlService.loadCsv(file.toPath());
                AlertHelper.showInfo("Dataset chargé", loadedDataset.size() + " lignes importées.");
            } catch (DomainException ex) {
                AlertHelper.showError("Erreur import CSV", ex.getMessage());
            }
        });

        trainBtn.setOnAction(e -> {
            try {
                List<LabeledSample<EquipmentFeatures, String>> source = loadedDataset.isEmpty()
                    ? mlService.loadCsv(Path.of("data/sample_equipment_telemetry.csv"))
                    : loadedDataset;
                EvaluationMetrics metrics = mlService.trainAndEvaluate(source, 0.8, 42L);
                modelStatusLabel.setText("Modèle : " + mlService.getModelVersion());
                metricsLabel.setText("Métriques : " + metrics.summary()
                    + " (train=" + metrics.trainSize() + ", test=" + metrics.testSize() + ")");
            } catch (DomainException ex) {
                AlertHelper.showError("Erreur entraînement ML", ex.getMessage());
            }
        });

        predictBtn.setOnAction(e -> {
            try {
                EquipmentFeatures features = new EquipmentFeatures(
                    Double.parseDouble(ageField.getText().trim()),
                    Double.parseDouble(failField.getText().trim()),
                    Double.parseDouble(powerField.getText().trim()),
                    Double.parseDouble(tempField.getText().trim()),
                    Double.parseDouble(critField.getText().trim())
                );
                PredictionRecord rec = mlService.predictForEquipment(eqField.getText().trim(), features);
                predictionRepo.save(rec);
                refreshPredictions();
                AlertHelper.showInfo("Prédiction enregistrée", rec.predictedRisk() + " (" + rec.modelVersion() + ")");
            } catch (NumberFormatException ex) {
                AlertHelper.showError("Saisie invalide", "Toutes les features doivent être numériques.");
            } catch (DomainException ex) {
                AlertHelper.showError("Prédiction refusée", ex.getMessage());
            }
        });

        TableView<PredictionViewRow> predTable = new TableView<>(predictionRows);
        predTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<PredictionViewRow, String> cId = new TableColumn<>("ID");
        cId.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().id()));
        TableColumn<PredictionViewRow, String> cTime = new TableColumn<>("Date");
        cTime.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().timestamp()));
        TableColumn<PredictionViewRow, String> cEq = new TableColumn<>("Équipement");
        cEq.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().equipmentCode()));
        TableColumn<PredictionViewRow, String> cVer = new TableColumn<>("Modèle");
        cVer.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().modelVersion()));
        TableColumn<PredictionViewRow, String> cRisk = new TableColumn<>("Risque");
        cRisk.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().predictedRisk()));
        TableColumn<PredictionViewRow, String> cConf = new TableColumn<>("Confiance");
        cConf.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().confidence()));
        Collections.addAll(predTable.getColumns(), cId, cTime, cEq, cVer, cRisk, cConf);


        HBox trainBar = new HBox(10, importBtn, trainBtn, modelStatusLabel);
        HBox predBar = new HBox(6,
            new Label("Code:"), eqField,
            new Label("Âge:"), ageField,
            new Label("Pannes:"), failField,
            new Label("kW:"), powerField,
            new Label("ΔT:"), tempField,
            new Label("Crit:"), critField,
            predictBtn
        );

        VBox layout = new VBox(12, trainBar, metricsLabel, predBar, new Label("Historique des prédictions"), predTable);
        layout.setPadding(new Insets(12));
        return new Tab("ML Lab", layout);
    }

    private Tab buildAnalyticsTab(Stage stage) {
        CategoryAxis xAxis = new CategoryAxis();
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Nombre de tickets");
        statusChart = new BarChart<>(xAxis, yAxis);
        statusChart.setTitle("Répartition des tickets par état");

        Button exportBtn = new Button("Exporter historique prédictions (CSV)");
        exportBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setInitialFileName("predictions_history.csv");
            File out = chooser.showSaveDialog(stage);
            if (out == null) return;
            try (BufferedWriter bw = Files.newBufferedWriter(out.toPath(), StandardCharsets.UTF_8)) {
                bw.write("id,timestamp,equipment_code,model_version,predicted_risk,confidence\n");
                for (PredictionViewRow r : predictionRows) {
                    bw.write(String.join(",", r.id(), r.timestamp(), r.equipmentCode(), r.modelVersion(), r.predictedRisk(), r.confidence()));
                    bw.newLine();
                }
                AlertHelper.showInfo("Export réussi", "Fichier enregistré : " + out.getName());
            } catch (IOException ex) {
                AlertHelper.showError("Erreur export", ex.getMessage());
            }
        });

        VBox layout = new VBox(12, exportBtn, statusChart);
        layout.setPadding(new Insets(12));
        return new Tab("Analytics", layout);
    }

    private void refreshTickets(String keyword, TicketStatus status, Priority minPriority) {
        List<MaintenanceTicket> list;
        if (keyword != null && !keyword.isBlank()) {
            list = ticketService.searchTickets(keyword);
        } else if (status != null || minPriority != null) {
            list = ticketService.filterTickets(status, minPriority);
        } else {
            list = ticketService.listTickets();
        }
        ticketRows.setAll(list.stream().map(TicketViewRow::from).toList());
        updateStatusChart(ticketService.listTickets());
    }

    private void refreshPredictions() {
        predictionRows.setAll(predictionRepo.findAll().stream().map(PredictionViewRow::from).toList());
    }

    private void updateStatusChart(List<MaintenanceTicket> allTickets) {
        if (statusChart == null) return;
        Map<TicketStatus, Integer> counts = new EnumMap<>(TicketStatus.class);
        for (MaintenanceTicket t : allTickets) {
            counts.merge(t.getStatus(), 1, Integer::sum);
        }
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.setName("Tickets");
        for (Map.Entry<TicketStatus, Integer> entry : counts.entrySet()) {
            series.getData().add(new XYChart.Data<>(entry.getKey().name(), entry.getValue()));
        }
        Collections.addAll(statusChart.getData(), series);
    }
}
