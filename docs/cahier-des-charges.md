**SCMEO (SmartCampus Maintenance & Energy Orchestrator)** — Cahier des charges complet, aligné sur le syllabus POO/UML de Dr. Abebaw Degu et sur le support *Lecture 6: Basic UML Modeling 1* ( sur l'adéquation exacte avec la notation attendue à l'oral,  sur les concepts issus du PDF fourni)[cite: 1, 2, 3, 4].

Le point faible classique de ce type de livrable est de produire un cahier des charges « décoratif » où les diagrammes ne correspondent pas aux classes Java : ici, chaque exigence, relation UML, garde d'état et package est verrouillée par un identifiant de traçabilité (`FR-*`, `UC-*`, `BR-*`, `PKG-*`).

---

## 1. Périmètre, exigences et traçabilité

* **Contexte** : Application Java desktop (JavaFX) d'orchestration de la maintenance et de la surveillance énergétique sur un campus multi-bâtiments, intégrant un module ML supervisé d'estimation de risque/délai .
* **Frontière du système** : L'application Java (UI, domaine, services, ML, persistance locale/embarquée) est à l'intérieur ; la base externe/CSV, l'horloge système et les opérateurs humains sont à l'extérieur [cite: 48].
* **Qualité des exigences** : Chaque exigence est vérifiable (ex. filtrage de 10 000 tickets < 500 ms, séparation stricte train/test 80/20 sans fuite) et rattachée à un cas d'utilisation et un test [cite: 43, 44, 45].

| ID | Type | Exigence vérifiable | Cas d'usage | Cible UML / Java |
| :--- | :--- | :--- | :--- | :--- |
| **FR-01** | Fonctionnelle | Créer, modifier, clôturer et filtrer des tickets de maintenance et équipements | UC-01, UC-02 | `TicketService`, `Repository<T,ID>` |
| **FR-02** | Fonctionnelle | Appliquer les transitions d'état gardées et rejeter les transitions invalides | UC-03 | `TicketStateMachine`, `InvalidTransitionException` |
| **FR-03** | Fonctionnelle | Importer un dataset CSV, entraîner un modèle supervisé sur split indépendant et évaluer | UC-04 | `DatasetLoader`, `MLTrainer`, `Evaluator` |
| **FR-04** | Fonctionnelle | Prédire un score/classe de risque, l'enregistrer dans l'historique et proposer un triage | UC-05 | `MLPredictor`, `PredictionRecord` |
| **NFR-01** | Non-fonctionnelle | Zéro fuite de données entre train et test ; métriques affichées à chaque entraînement | UC-04 | `DatasetSplit` |
| **NFR-02** | Non-fonctionnelle | Messages d'erreur explicites dans la GUI et persistance transactionnelle | UC-01..UC-05 | `ValidationException`, `PersistenceException` |

### Règles métier (`BR`)
* **BR-01 (Capacité technicien)** : Un technicien ne peut pas dépasser `maxActiveTickets` (ex. 5) tickets en `ASSIGNED` / `IN_PROGRESS`.
* **BR-02 (Criticité SLA)** : Un ticket lié à un `CRITICAL` equipment (ex. salle serveur) reçoit une priorité plancher `HIGH` ou `CRITICAL`.
* **BR-03 (Immutabilité d'audit)** : Tout changement d'état génère un `AuditEntry` horodaté non modifiable.
* **BR-04 (Intégrité ML)** : Aucune prédiction ne peut être exécutée sans un `ModelArtifact` entraîné et validé (`modelId != null`).

---

## 2. Acteurs, scénarios et cas d'utilisation

* **Acteurs** : `CampusReporter` (étudiant/staff), `Technician` (hérite de `StaffMember`), `MaintenanceManager`, `SystemAdmin`, `ExternalDatasetSource` (acteur secondaire / système externe) [cite: 48, 49, 56].
* **Relations de cas d'utilisation** :
  * **Association** : `CampusReporter` -> `Report Ticket` ; `MaintenanceManager` -> `Assign Technician`, `Train & Evaluate Model`[cite: 56].
  * **« include »** : `Create Ticket` *include* `Validate Input & Business Rules`[cite: 56, 57].
  * **« extend »** : `Escalate SLA Breach` *extend* `Manage Ticket` (point d'extension : `slaBreached`) ; `Export Prediction Report` *extend* `View Prediction History`[cite: 56, 57].
  * **Généralisation** : `SeniorTechnician` généralise `Technician` [cite: 56].

### Spécification type (UC-03 : Transition d'état d'un ticket)
* **Acteur principal** : `Technician` / `MaintenanceManager`[cite: 54].
* **Précondition** : Ticket existant et non `CLOSED`[cite: 54].
* **Flux principal** : Sélection du ticket -> choix de l'événement (`START_WORK`, `BLOCK`, `RESOLVE`) -> vérification des gardes (`BR-01`, `BR-02`) -> mise à jour de l'état -> ajout d'`AuditEntry` -> persistance[cite: 54].
* **Flux alternatifs / exceptions** : `A1` Garde échouée -> levée de `InvalidStateTransitionException` -> affichage d'une alerte GUI sans mutation[cite: 55].

---

## 3. Architecture modulaire & classes Java (mapping *Lecture 6*)

Le modèle respecte les quatre blocs de *Lecture 6* (**Structural**, **Behavioral**, **Grouping/Packages**, **Annotational/Notes**) avec une séparation stricte des couches [cite: 10, 20, 21]:

```text
com.scmeo
 ├── domain        (Entités, Value Objects, Enums, State Machine, Exceptions)
 ├── service       (Orchestration métier, SLA, Audit, Workflow)
 ├── repository    (Interfaces génériques + JDBC/SQLite + CSV/JSON)
 ├── ml            (Preprocessing, Split, Trainer, Evaluator, Predictor, Registry)
 └── ui            (Controllers JavaFX, ViewModels, Charts, Dialogs)
```

### Classes, interfaces et relations clés (Diagramme de classes)
* **Interfaces / Contrats (Réalisation)** : `Identifiable<ID>`, `Auditable`, `Schedulable`, `Repository<T, ID>`, `SupervisedModel<X, Y>`[cite: 14, 25].
* **Abstraction / Généralisation** :
  * `BaseEntity<ID>` (abstrait : `id`, `createdAt`, `equals`/`hashCode` sur `id`) -> `CampusNode`, `Equipment`, `MaintenanceTicket`, `UserAccount`[cite: 13, 25].
  * `Equipment` (abstrait) -> `HvacUnit`, `ServerRack`, `LightingController` (surcharge de `computeRiskFactor()` + redéfinition `estimateMaintenanceCost()`)[cite: 25].
* **Composition (losange plein)** : `Building` *1* *--* `1..*` `Zone` (une zone n'existe pas sans son bâtiment) ; `MaintenanceTicket` *1* *--* `1..*` `AuditEntry`[cite: 24].
* **Agrégation (losange vide)** : `Zone` *1* *o--* `0..*` `Equipment` ; `MaintenanceTeam` *1* *o--* `0..*` `Technician`[cite: 23].
* **Association** : `MaintenanceTicket` *0..** `---` *0..1* `Technician`[cite: 23].
* **Dépendance** : `TicketService` `..>` `MLPredictor` ; `MLTrainer` `..>` `DatasetSplit`[cite: 22].

### Surcharge vs redéfinition (preuve POO à l'oral)
* **Surcharge (`overload`)** : `TicketRepository.findByFilter(TicketStatus status)` et `findByFilter(TicketStatus status, Priority minPriority)`.
* **Redéfinition (`override`)** : `HvacUnit.calculateEnergyScore()` vs `ServerRack.calculateEnergyScore()`.

---

## 4. Diagrammes UML à produire (spécifications prêtes pour Draw.io / PlantUML)

1. **Diagramme de packages** : 5 packages ci-dessus + dépendances unidirectionnelles (`ui -> service -> domain`, `service -> repository`, `service -> ml`, `ml -> domain`)[cite: 20].
2. **Diagramme d'objets (instantané)** : `campusMain:Campus`, `bldgA:Building`, `rack01:ServerRack(load=0.92)`, `t42:MaintenanceTicket(state=IN_PROGRESS)`[cite: 27].
3. **Diagramme de séquence (Prédiction & Triage)** : `UIController -> OrchestrationService -> DatasetLoader -> MLTrainer/Evaluator -> MLPredictor -> TicketRepository -> AuditLog`[cite: 29].
4. **Diagramme de communication** : mêmes participants numérotés (`1: loadCsv()`, `2: splitTrainTest()`, `3: evaluate()`, `4: savePrediction()`) pour montrer la topologie des liens[cite: 30].
5. **Diagramme d'activité (avec couloirs / swimlanes)** : couloirs `Reporter`, `System/Service`, `ML Engine`, `Technician` ; nœud de décision `[risk >= THRESHOLD]` -> escalade SLA[cite: 33, 34].
6. **Diagramme d'états (`MaintenanceTicket`)** :
   * États : `NEW`, `TRIAGED`, `ASSIGNED`, `IN_PROGRESS`, `BLOCKED`, `RESOLVED`, `CLOSED`, `CANCELLED`[cite: 19, 31, 32].
   * Gardes : `ASSIGNED -> IN_PROGRESS [technician.hasCapacity() && assignedTech != null]`, `IN_PROGRESS -> RESOLVED [diagnosticNotes.isNotBlank()]`[cite: 19, 31].
7. **Diagramme de composants** : `GUI Module`, `Core Domain & Services`, `ML Engine Component`, `Persistence Component` avec interfaces fournies/requises (`IModelInference`, `ITicketStore`)[cite: 15, 35].
8. **Diagramme de déploiement** : nœud `Workstation (JVM 21 + JavaFX)` hébergeant `scmeo-app.jar`, nœud `Local Storage (SQLite DB + models/*.bin)` reliés par chemin de communication JDBC/File I/O[cite: 16, 36].

---

## 5. Intégration ML supervisée & GUI

* **Jeu de données** : Dataset tabulaire labellisé (ex. maintenance prédictive/équipement + charge énergétique) ; features : `equipmentAgeMonths`, `prevFailuresCount`, `avgPowerKw`, `tempDelta`, `zoneCriticality` ; cible : `failureRiskClass` (classification multi-classe : `LOW`, `MEDIUM`, `HIGH`) ou `repairHours` (régression) .
* **Protocole anti-fuite** : `DatasetSplit` (stratifié ou temporel) -> `Preprocessor` *fit* uniquement sur `trainSet`, *transform* sur `testSet` -> métriques (`Accuracy`, `Macro-F1`, `Confusion Matrix` ou `MAE`/`RMSE`) .
* **GUI (JavaFX)** :
  * Onglet **Tickets & Équipements** : CRUD, recherche multi-critères, filtres d'état, vue détail avec historique d'audit.
  * Onglet **ML Lab** : import CSV, aperçu schéma + validation, bouton Train/Evaluate, tableau des métriques, prédiction unitaire/lot, **Prediction History** persistée.
  * Onglet **Analytics** : histogramme des pannes par bâtiment, courbe de dérive/scores, export CSV.

---

## 6. Grille de cohérence pour la soutenance

* **Forward / Reverse / Round-Trip** : Expliquer que le diagramme de classes guide l'ossature Java, mais que la logique de garde d'état et les tests d'intégration restent maintenus manuellement [cite: 7, 8].
* **Preuve anti-CRUD** : Montrer en direct un test unitaire qui échoue sur une transition interdite (`CLOSED -> IN_PROGRESS`) et un test d'intégration qui vérifie l'enregistrement d'une prédiction liée à un `modelVersion`.