## ADDED Requirements

### Requirement: Clue-Jam-Karte aus einem PDF vorschlagen

Das System SHALL berechtigten Lehrkräften und Admins einen Clue-Jam-Vorschlag mit genau sechs unterschiedlichen Begriffen aus PDF-Text anbieten.

#### Scenario: Vorschlag in den Editor übernehmen

- **WHEN** eine berechtigte Person einen Vorschlag erzeugt und die Begriffe und Quellen geprüft hat
- **THEN** kann sie eine bearbeitbare Karte in den Editor übernehmen
- **AND** bestehende Inhalte bleiben erhalten und das Spiel wird erst ausdrücklich gespeichert.

#### Scenario: Quellen des Vorschlags prüfen

- **WHEN** ein Clue-Jam-Vorschlag angezeigt oder als JSON heruntergeladen wird
- **THEN** hat jeder Begriff eine ursprüngliche PDF-Seitennummer und ein Originalzitat aus dem verarbeiteten Abschnitt.

### Requirement: PDF-Seitenauswahl vorbelegen

Das System SHALL in beiden KI-Abläufen das gesamte PDF auswählen, solange die Lehrkraft keinen Seitenbereich angibt.

#### Scenario: Gesamtauszug ist zu groß

- **WHEN** der auslesbare Text die bestehende Auftragsgrenze überschreitet
- **THEN** bittet das System um einen kleineren Bereich, bevor es Ollama kontaktiert.
