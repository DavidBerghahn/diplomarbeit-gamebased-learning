## ADDED Requirements

### Requirement: Abschnittsweise PDF-Generierung

Das System SHALL textreiche Seitenauszüge innerhalb eines begrenzten Eingabebudgets sequenziell verarbeiten und daraus einen einzigen validierten Smart10-Vorschlag erzeugen.

#### Scenario: Mehrere Abschnitte ergeben ein Spiel

- **WHEN** ein erlaubter PDF-Auszug mehrere Modellanfragen erfordert
- **THEN** liefert das System zwölf fortlaufend nummerierte Karten mit sechs wahren und sechs falschen Aussagen unter einer gemeinsamen Frage
- **AND** die Quellenseiten entsprechen den physischen PDF-Seiten der jeweils übermittelten Abschnitte.

#### Scenario: Quellenstelle über eine ID ausgewählt

- **WHEN** Ollama in einem Abschnitt eine gültige Quellen-ID zurückgibt
- **THEN** setzt das Backend Seite und Zitat aus der dazugehörigen Originalstelle
- **AND** eine unbekannte ID wird wie eine ungültige Quelle behandelt.

#### Scenario: Ungültige Karte in einem Abschnitt

- **WHEN** die Karten eines Abschnitts ein ungültiges Zitat oder eine doppelte Aussage enthalten
- **THEN** wiederholt das System die Generierung nur für diesen Abschnitt höchstens einmal
- **AND** bei erneutem Fehler bleibt der Vorschlag gesperrt.

#### Scenario: Laufende Generierung über mehrere Abschnitte

- **WHEN** die Lehrkraft die Generierung im Editor verfolgt
- **THEN** bleibt der Vorschlag bis zur Abschlussprüfung gesperrt und der Kartenfortschritt berücksichtigt alle bereits bearbeiteten Abschnitte.

#### Scenario: Auszug überschreitet die Auftragsgrenze

- **WHEN** Upload, Seitenzahl oder extrahierter Text die festgelegte Grenze überschreitet
- **THEN** erhält die Lehrkraft eine verständliche Meldung, bevor Ollama aufgerufen wird.
