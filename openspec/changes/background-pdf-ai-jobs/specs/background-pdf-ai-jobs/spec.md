## ADDED Requirements

### Requirement: Lehrkräfte können PDF-Aufträge im Hintergrund verfolgen

Das System SHALL pro aktivem Lehrkraft- oder Adminkonto bis zu fünf aktive PDF-Uploads (mit wartenden oder laufenden Blöcken) zulassen und Modellaufrufe nacheinander ausführen.

#### Scenario: Die Lehrkraft wechselt die Seite

- **WHEN** die Lehrkraft nach Annahme eines Uploads auf eine andere Seite wechselt
- **THEN** läuft der Auftrag weiter und sein nächster Status ist im Reiter „KI-Generierung“ sichtbar.

#### Scenario: Fünf Aufträge sind aktiv

- **WHEN** dieselbe Lehrkraft bereits fünf aktive PDF-Uploads hat
- **THEN** weist der Server den weiteren Auftrag ab, bis ein Platz frei wird.

#### Scenario: Auftragsgrenzen und PDF-Aufbewahrung

- **WHEN** ein PDF-Auftrag angenommen wird
- **THEN** gelangen ausschließlich der ausgelesene Text und die nötigen Metadaten in die Warteschlange
- **AND** Auftragsstatus und Vorschlag sind nur über das zugehörige Konto abrufbar.

#### Scenario: Ein Vorschlag ist fertig

- **WHEN** die Lehrkraft einen fertigen Vorschlag öffnet
- **THEN** kann sie ihn im passenden Spielstudio prüfen und manuell übernehmen.

#### Scenario: Die Lehrkraft öffnet einen wartenden oder laufenden Auftrag

- **WHEN** eine Lehrkraft im Reiter „KI-Generierung“ den Spielentwurf eines eigenen Auftrags öffnet
- **THEN** zeigt das Spielstudio den zugehörigen Entwurf und seine Aufträge
- **AND** beide Ansichten zeigen während der Generierung einen Fortschrittsbalken und bieten einen Abbruch an.

#### Scenario: Die Lehrkraft benötigt den nächsten Block vor Abschluss des ersten

- **WHEN** für denselben Entwurf ein PDF-Auszug bereits akzeptiert wurde
- **THEN** kann ein weiterer Auftrag denselben Text ohne erneuten Upload verwenden
- **AND** die Lehrkraft kann alternativ eine andere PDF-Datei in dieselbe Warteschlange einreihen.

#### Scenario: Weitere Brain-12-Fragekarte aus denselben Seiten erzeugen

- **WHEN** eine weitere Brain-12-Fragekarte auf demselben PDF-Auszug basiert
- **THEN** bleiben bereits validierte neue Aussagen erhalten, wenn ein anderer Teil des Vorschlags ein Duplikat enthält
- **AND** nur fehlende Positionen werden innerhalb der bestehenden Zeitgrenze mit ausgewählten Originalquellen erneut angefordert
- **AND** die vollständige Fragekarte wird erst nach Prüfung aller zwölf Aussagen, Quellen und der Wahr/Falsch-Verteilung freigegeben.

#### Scenario: Die Lehrkraft bricht einen eigenen Auftrag ab

- **WHEN** die Lehrkraft einen eigenen wartenden oder laufenden Auftrag abbricht
- **THEN** verschwindet er aus der Liste; der Uploadplatz wird frei, sobald kein Block dieses PDFs mehr aktiv ist
- **AND** vorher akzeptierte Folgeaufträge laufen mit ihrer bereits übernommenen Textquelle weiter.

#### Scenario: Ein Spiel mit offenen KI-Aufträgen wird gespeichert

- **WHEN** eine Lehrkraft oder ein Administrator einen eigenen zugeordneten Studioentwurf erfolgreich als Spiel speichert
- **THEN** referenzieren seine vorhandenen KI-Aufträge das gespeicherte Spiel
- **AND** der Auftragsreiter bietet „Spiel bearbeiten“ und prüft beim Öffnen die Schreibberechtigung auf das Spiel
- **AND** ein fehlgeschlagenes Speichern ändert die Zuordnung nicht.

### Requirement: Mehrfach-PDF-Aufträge und wählbare Blockanzahl

Das System SHALL pro Einreichung bis zu fünf PDF-Dokumente mit jeweils bis zu 10 MiB und insgesamt höchstens 200 tatsächlichen Dokumentseiten akzeptieren. Pro Dokument SHALL eine Anzahl von eins bis fünf Frageblöcken auswählbar sein. Ausschließlich ausgelesener Text und erforderliche Herkunftsdaten dürfen vorübergehend im RAM gehalten werden.

#### Scenario: Mehrere Dokumente einreihen

- **WHEN** eine berechtigte Person zwei PDFs auswählt und drei beziehungsweise zwei Blöcke anfordert
- **THEN** werden nach erfolgreicher Gesamtprüfung fünf einzelne FIFO-Aufträge mit zwei gemeinsamen Upload-IDs angelegt
- **AND** die fünf Blöcke sind einzeln überprüfbar und die beiden PDFs belegen zwei der maximal fünf aktiven Uploadplätze.

#### Scenario: Seitenlimit oder Kapazität überschritten

- **WHEN** die tatsächliche Seitensumme über 200 oder die aktive Uploadkapazität über fünf liegt
- **THEN** wird die Einreichung als Ganzes abgelehnt
- **AND** kein Block dieser Einreichung beginnt mit der Generierung.

#### Scenario: Vorbereitung und Navigation

- **WHEN** die Person während der Vorbereitung oder Generierung innerhalb der Anwendung navigiert
- **THEN** zeigt der gemeinsame Auftragsreiter die laufende Vorbereitung beziehungsweise die gruppierten Aufträge an
- **AND** der zugehörige Entwurf und die einzelnen Ergebnisse bleiben nach Annahme erreichbar.
