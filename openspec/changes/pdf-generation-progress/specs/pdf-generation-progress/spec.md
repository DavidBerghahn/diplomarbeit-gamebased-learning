# Spec Delta

## Purpose
Lehrkräfte können während der PDF-Fragenerstellung den tatsächlichen Verarbeitungsschritt und die Zahl bereits erzeugter Karten nachvollziehen.

## ADDED Requirements

### Requirement: Tatsächlicher Generierungsfortschritt
Das System SHALL während der Erstellung die PDF-Verarbeitung, Modellvorbereitung, Kartenproduktion und abschließende Prüfung unterscheiden. Es SHALL ausschließlich vollständig empfangene Karten zählen und keinen geschätzten Zeitfortschritt als tatsächlichen Gesamtprozentwert darstellen.

#### Scenario: Teilweise erzeugter Vorschlag
- **WHEN** fünf vollständige Karten empfangen wurden und die Generierung weiterläuft
- **THEN** zeigt der Browser fünf von zwölf erzeugten Karten und die laufende Phase, ohne eine fertige Vorschau freizugeben.

#### Scenario: Modell wird vorbereitet
- **WHEN** nach der PDF-Auswertung noch keine Modellantwort eingetroffen ist
- **THEN** zeigt der Browser die Vorbereitung mit unbestimmtem Fortschritt und der bisher verstrichenen Zeit.

#### Scenario: Temporär keine Modellantwort
- **WHEN** Ollama noch keine weitere Antwort liefert und die Anfrage weiterläuft
- **THEN** sendet der Server alle zehn Sekunden ein Statussignal, damit die Verbindung während der Wartezeit aktiv bleibt
- **AND** die Zahl der fertigen Karten ändert sich erst mit einer vollständig empfangenen Karte.

### Requirement: Abschluss erst nach Validierung
Das System SHALL einen Vorschlag erst nach erfolgreicher Struktur- und Quellenprüfung als fertig anzeigen. Bestehende manuelle Prüfung und Übernahme SHALL erhalten bleiben.

#### Scenario: Alle Karten erzeugt, Quellen ungültig
- **WHEN** zwölf Karten erzeugt wurden, aber eine Quellenangabe nicht passt
- **THEN** erscheint ein Fehler und kein fertiger oder übernehmbarer Vorschlag.

### Requirement: Abbruch, Fehler und Zugriffsschutz
Das System SHALL dieselben aktiven Lehrkraft-/Adminrechte wie beim synchronen Endpunkt verlangen, gleichzeitige Generierungen begrenzen und Streams ohne dauerhafte Uploads oder Aufträge verarbeiten. Abbruch, Verbindungsfehler und Zeitlimit SHALL die Warteanzeige beenden und vorhandene Editorinhalte erhalten.

#### Scenario: Abbruch und erneuter Versuch
- **WHEN** die Lehrkraft den laufenden Vorgang abbricht
- **THEN** wird der Browserrequest beendet, es gibt keine Teilübernahme und ein neuer Versuch ist möglich.

#### Scenario: Fehlender Abschluss
- **WHEN** die Verbindung ohne erfolgreich geprüftes Endergebnis endet
- **THEN** meldet der Browser die Unterbrechung statt Erfolg.

#### Scenario: Nicht berechtigte Person
- **WHEN** eine nicht angemeldete, inaktive oder als Schüler angemeldete Person den Stream startet
- **THEN** wird sie vor der PDF-Verarbeitung und Generierung abgewiesen.
