## ADDED Requirements

### Requirement: Abschnittsweise PDF-Generierung

Das System SHALL textreiche Seitenauszüge innerhalb eines begrenzten Eingabebudgets sequenziell verarbeiten und daraus einen einzigen validierten Smart10-Vorschlag erzeugen.

#### Scenario: Mehrere Abschnitte ergeben ein Spiel

- **WHEN** ein erlaubter PDF-Auszug mehrere Modellanfragen erfordert
- **THEN** liefert das System zwölf fortlaufend nummerierte Karten mit einer zufällig gewählten Verteilung wahrer und falscher Aussagen unter einer gemeinsamen Frage mit zufällig gemischter Reihenfolge der Lösungen
- **AND** die Quellenseiten entsprechen den physischen PDF-Seiten der jeweils übermittelten Abschnitte.

#### Scenario: Unterschiedliche Anzahl wahrer und falscher Aussagen

- **WHEN** eine Brain-12-Fragekarte aus einem PDF erzeugt wird
- **THEN** enthält sie genau zwölf Aussagen, darunter mindestens eine wahre und eine falsche Aussage
- **AND** das zufällige Verhältnis kann beispielsweise acht wahre und vier falsche Aussagen betragen; bei Wiederholungen bleiben die bereits geprüften Lösungen erhalten.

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

#### Scenario: Großes Dokument mit ausgewähltem Auszug

- **WHEN** eine berechtigte Person ein PDF mit bis zu 10 MiB und 200 physischen Seiten hochlädt und einen gültigen Auszug auswählt
- **THEN** verarbeitet das System den extrahierten Text des Auszugs im Arbeitsspeicher
- **AND** hinterlegt die PDF-Datei nicht dauerhaft.

#### Scenario: Ausgewählte Seite enthält keinen verwertbaren Text

- **WHEN** die Auswahl sowohl verwertbare Textseiten als auch Seiten ohne ausreichend auslesbaren Text enthält
- **THEN** nennt der Vorschlag die übersprungenen PDF-Seiten und bewahrt die ursprünglichen Seitennummern der verwendeten Quellen.
- **AND** wenn keine der ausgewählten Seiten verwertbaren Text enthält, endet der Auftrag vor der Modellanfrage.

#### Scenario: Auszug überschreitet die Auftragsgrenze

- **WHEN** Upload, Seitenzahl oder extrahierter Text die festgelegte Grenze überschreitet
- **THEN** erhält die Lehrkraft eine verständliche Meldung, bevor Ollama aufgerufen wird.

### Requirement: Weitere Frageblöcke aus demselben Auszug

Der Brain-12-Editor SHALL weitere Blöcke aus dem aktuell ausgewählten PDF-Auszug ermöglichen. Nach der ersten erfolgreichen Generierung bleibt ausschließlich der ausgewählte Text für Folgeanfragen vorübergehend im Arbeitsspeicher verfügbar.

#### Scenario: Ein zweiter Block aus demselben Auszug

- **WHEN** eine Lehrkraft mit einer gültigen Referenz einen weiteren Frageblock anfordert
- **THEN** überträgt der Editor den PDF-Inhalt nicht erneut und sendet vorhandene Fragen und Aussagen als Ausschlussliste
- **AND** der Vorschlag enthält eine neue Frage und zwölf neue Aussagen mit PDF-Quellen.

#### Scenario: Der Auszug liefert keine ausreichenden neuen Inhalte

- **WHEN** die KI auch nach der begrenzten Wiederholung keinen vollständigen Vorschlag ohne erkannte Wiederholungen erzeugt
- **THEN** meldet der Editor den Fehler und erhält die bisherigen Frageblöcke.

#### Scenario: Referenz ist abgelaufen oder gehört einem anderen Konto

- **WHEN** eine Referenz nicht mehr verfügbar oder der anfragenden Lehrkraft nicht zugeordnet ist
- **THEN** gibt der Server keinen PDF-Text und keinen Vorschlag für diese Referenz zurück
- **AND** der Editor lädt die Datei erst nach einem erneuten Klick auf die Generierung wieder hoch.
