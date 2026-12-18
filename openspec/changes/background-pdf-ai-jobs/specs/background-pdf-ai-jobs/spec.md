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

#### Scenario: Die Lehrkraft öffnet einen wartenden oder laufenden Auftrag

- **WHEN** eine Lehrkraft im Reiter „KI-Aufträge“ den Spielentwurf eines eigenen Auftrags öffnet
- **THEN** zeigt das Spielstudio den zugehörigen Entwurf und seine Aufträge
- **AND** beide Ansichten zeigen während der Generierung einen Fortschrittsbalken und bieten einen Abbruch an.

#### Scenario: Die Lehrkraft benötigt den nächsten Block vor Abschluss des ersten

- **WHEN** für denselben Entwurf ein PDF-Auszug bereits akzeptiert wurde
- **THEN** kann ein weiterer Auftrag denselben Text ohne erneuten Upload verwenden
- **AND** die Lehrkraft kann alternativ eine andere PDF-Datei in dieselbe Warteschlange einreihen.

#### Scenario: Die Lehrkraft bricht einen eigenen Auftrag ab

- **WHEN** die Lehrkraft einen eigenen wartenden oder laufenden Auftrag abbricht
- **THEN** verschwindet er aus der Liste und gibt seinen Warteschlangenplatz frei
- **AND** vorher akzeptierte Folgeaufträge laufen mit ihrer bereits übernommenen Textquelle weiter.

#### Scenario: Ein Spiel mit offenen KI-Aufträgen wird gespeichert

- **WHEN** eine Lehrkraft oder ein Administrator einen eigenen zugeordneten Studioentwurf erfolgreich als Spiel speichert
- **THEN** referenzieren seine vorhandenen KI-Aufträge das gespeicherte Spiel
- **AND** der Auftragsreiter bietet „Spiel bearbeiten“ und prüft beim Öffnen die Schreibberechtigung auf das Spiel
- **AND** ein fehlgeschlagenes Speichern ändert die Zuordnung nicht.
