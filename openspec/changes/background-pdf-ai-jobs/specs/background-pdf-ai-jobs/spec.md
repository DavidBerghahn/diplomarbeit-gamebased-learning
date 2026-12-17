## ADDED Requirements

### Requirement: Lehrkräfte können PDF-Aufträge im Hintergrund verfolgen

Das System SHALL pro aktivem Lehrkraft- oder Adminkonto bis zu fünf wartende oder laufende PDF-Aufträge zulassen und Modellaufrufe nacheinander ausführen.

#### Scenario: Die Lehrkraft wechselt die Seite

- **WHEN** die Lehrkraft nach Annahme eines Uploads auf eine andere Seite wechselt
- **THEN** läuft der Auftrag weiter und sein nächster Status ist im Reiter „KI-Aufträge“ sichtbar.

#### Scenario: Fünf Aufträge sind aktiv

- **WHEN** dieselbe Lehrkraft bereits fünf Uploads, wartende oder laufende Aufträge hat
- **THEN** weist der Server den weiteren Auftrag ab, bis ein Platz frei wird.

#### Scenario: Auftragsgrenzen und PDF-Aufbewahrung

- **WHEN** ein PDF-Auftrag angenommen wird
- **THEN** gelangen ausschließlich der ausgelesene Text und die nötigen Metadaten in die Warteschlange
- **AND** Auftragsstatus und Vorschlag sind nur über das zugehörige Konto abrufbar.

#### Scenario: Ein Vorschlag ist fertig

- **WHEN** die Lehrkraft einen fertigen Vorschlag öffnet
- **THEN** kann sie ihn im passenden Spielstudio prüfen und manuell übernehmen.
