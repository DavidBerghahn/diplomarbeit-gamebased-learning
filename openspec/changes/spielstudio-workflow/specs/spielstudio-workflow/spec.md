## Purpose

Das Spielstudio führt Lehrkräfte von den Grunddaten bis zum Speichern eines Spiels.

## ADDED Requirements

### Requirement: Geführtes Spielstudio
Das Spielstudio SHALL Einrichtung, Inhalte und Prüfung in drei Schritten anzeigen und die Eingaben beim Wechsel zwischen den Schritten erhalten.

#### Scenario: Spiel erstellen
- **WHEN** eine Lehrkraft Titel, Spieltyp und gegebenenfalls Brain-12-Modus festlegt
- **THEN** kann sie die Inhalte bearbeiten und anschließend die Zusammenfassung mit Sichtbarkeit öffnen.

#### Scenario: Validierung vor dem Speichern
- **WHEN** die Zusammenfassung unvollständige Angaben enthält
- **THEN** verlinkt sie zur betroffenen Eingabe und verhindert das Speichern, bis die Pflichtangaben vollständig sind.

### Requirement: Einzelne Inhalte bearbeiten
Das Spielstudio SHALL pro Frage oder Begriffskarte den Fortschritt anzeigen und jeweils den ausgewählten Eintrag zur Bearbeitung öffnen.

#### Scenario: Mehrere Fragen importieren
- **WHEN** mehrere Fragen hinzugefügt werden
- **THEN** erscheinen sie in der Liste, können einzeln geöffnet werden und behalten beim Wechsel ihre Eingaben.

#### Scenario: Brain-12-Fragetypen gemeinsam per CSV importieren
- **WHEN** eine Brain-12-CSV vollständige Fragen der Typen `TRUE_FALSE`, `FREE_TEXT` und `ORDERING` enthält
- **THEN** übernimmt das Spielstudio die Typen pro Frage unabhängig vom Modus für manuell angelegte Fragen
- **AND** zeigt den Typ in der Prüfung und speichert jeden Block mit seinen typgerechten Lösungen
- **AND** die Brain-12-Downloadvorlage enthält einen Beispielblock je Typ.

#### Scenario: Entfernen und wiederherstellen
- **WHEN** eine Frage oder Karte entfernt beziehungsweise geleert wird
- **THEN** kann sie mit der bestehenden Wiederherstellungsfunktion im offenen Editor zurückgeholt werden.

### Requirement: Spielkopien vorbereiten und speichern
Das Spielstudio SHALL Lehrkräften erlaubte Spiele als bearbeitbare Kopiervorlage anbieten. Es SHALL die Kopie erst mit dem finalen Speichern anlegen.

#### Scenario: Eine ältere Clue-Jam-Karte kopieren
- **WHEN** eine Lehrkraft ein Spiel mit einer Karte aus fünf Begriffen zum Kopieren lädt
- **THEN** zeigt der Editor ein leeres sechstes Feld und lässt die Kopie erst nach der Ergänzung speichern.

#### Scenario: Kopie fertigstellen
- **WHEN** eine Lehrkraft die vollständige Kopie speichert
- **THEN** entsteht ein eigenes Spiel mit den bearbeiteten Inhalten und der gewählten Sichtbarkeit, während das Quellspiel unverändert bleibt.

### Requirement: PDF-KI in der Inhaltsphase anzeigen
Das Spielstudio SHALL den PDF-Upload für die unterstützten Spielmodi in Phase 2 direkt sichtbar machen.

#### Scenario: Phase 2 für Brain 12 oder Clue Jam öffnen
- **WHEN** eine Lehrkraft Inhalte für Clue Jam oder den Brain-12-Modus Wahr oder falsch bearbeitet
- **THEN** erscheint der PDF-Upload vor den weiteren Inhaltsquellen.

### Requirement: Geführte Eingaben und einheitlicher Import
Das Spielstudio SHALL Spieltyp und Brain-12-Modi mit Beispielen anzeigen, Fächer und passende Tags vorschlagen und eigene Eingaben zulassen.

#### Scenario: Inhalte importieren
- **WHEN** eine Lehrkraft eine PDF- oder CSV-Datei auswählt
- **THEN** zeigt das Spielstudio den Dateinamen bei der einheitlich gestalteten Auswahl. Ein erfolgreicher CSV-Import meldet die Anzahl der hinzugefügten Inhalte.

#### Scenario: Vorschläge kompakt prüfen und übernehmen

- **WHEN** eine Lehrkraft einen fertigen PDF-Vorschlag öffnet
- **THEN** zeigt das Spielstudio eine kompakte Liste mit Aussagen, Kurzlösungen und Seitenangaben
- **AND** Begründungen und Zitate lassen sich je Karte ausklappen
- **AND** die Lehrkraft kann den Vorschlag direkt übernehmen.

#### Scenario: Die Herkunft eines Frageblocks bleibt erkennbar

- **WHEN** die Lehrkraft im offenen Entwurf übernommene Fragen zusammen mit manuellen und CSV-Fragen bearbeitet
- **THEN** zeigt die Fragenliste den PDF-Dateinamen und gegebenenfalls den Seitenbereich am jeweiligen Block
- **AND** CSV und die Auswahl vorhandener Inhalte sind unter „Vorhandene Karten oder Dateien verwenden“ erreichbar.

#### Scenario: Gespeichertes Spiel bearbeiten

- **WHEN** eine Lehrkraft eines ihrer Spiele oder ein Administrator ein beliebiges Spiel in der Verwaltung öffnet
- **THEN** bietet das Spielstudio bei Brain 12 und Clue Jam die Bearbeitung der gespeicherten Fragen und Grunddaten an
- **AND** bei älteren Spielformaten bearbeitet es die Grunddaten und Sichtbarkeit unter Erhalt der Fragen und Lösungen.

#### Scenario: Spielaktionen aus dem Kartenmenü aufrufen

- **WHEN** eine berechtigte Person das Drei-Punkte-Menü einer Karte in „Meine Spiele“ öffnet
- **THEN** sind Bearbeiten, gegebenenfalls Kopieren, Sichtbarkeitswechsel und Löschen erreichbar
- **AND** nach bestätigtem Löschen verschwindet das Spiel aus der Bibliothek, während abgeschlossene Runden und deren Punkte erhalten bleiben.

#### Scenario: Persönliche Spiele und allgemeine Spieleverwaltung

- **WHEN** eine Lehrkraft oder ein Administrator „Meine Spiele“ öffnet
- **THEN** enthält die Liste ausschließlich Spiele mit der eigenen gespeicherten Eigentümer-ID
- **AND** ein aktiver Administrator kann zu „Alle Spiele“ wechseln und auch fremde, private oder besitzerlose Spiele verwalten.
