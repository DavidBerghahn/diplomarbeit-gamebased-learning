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

#### Scenario: Entfernen und wiederherstellen
- **WHEN** eine Frage oder Karte entfernt beziehungsweise geleert wird
- **THEN** kann sie mit der bestehenden Wiederherstellungsfunktion im offenen Editor zurückgeholt werden.
