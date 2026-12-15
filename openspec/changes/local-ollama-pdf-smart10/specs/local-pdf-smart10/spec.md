# Spec Delta

## Purpose

Dieser Prototyp erzeugt lokal einen nachvollziehbaren Smart10-Vorschlag aus ausgewählten Seiten eines Text-PDFs und trennt maschinelle Quellenkontrolle von fachlicher Prüfung.

## ADDED Requirements

### Requirement: Auswahl und lokale Verarbeitung
Das Werkzeug SHALL beliebige lokale PDFs mit auswählbarem Text und eine explizite Auswahl physischer Seiten (1-basiert, Bereiche und Einzelseiten) akzeptieren. Es SHALL nur diese Seiten an einen lokalen Ollama-Dienst senden. Leere, verschlüsselte oder zu große Eingaben und ungültige Seiten SHALL verständlich abgewiesen werden, ohne stilles Kürzen oder OCR-Versprechen.

#### Scenario: Nur zwei ausgewählte Seiten
- **WHEN** eine PDF-Datei und die Auswahl `1-2` übergeben werden
- **THEN** enthält die Modellanfrage nur den Text dieser Seiten mit ihren echten Seitenzahlen

#### Scenario: Scan oder ungültiger Bereich
- **WHEN** Seiten keinen extrahierbaren Text besitzen oder außerhalb des Dokuments liegen
- **THEN** endet der Aufruf vor einer Generierung mit einer konkreten Fehlermeldung

### Requirement: Vollständiger Vorschlag mit Quellen
Ein erfolgreicher Vorschlag SHALL genau eine zentrale Frage und zwölf unterschiedliche Aussagen enthalten. Jede Karte SHALL eine Boolean-Lösung, Begründung und eine Quelle mit ausgewählter Seitenzahl und wörtlichem Zitat besitzen. Genau sechs Aussagen SHALL wahr und sechs falsch sein. Die lokale Prüfung SHALL fehlende Felder, falsche Typen, Duplikate, falsche Seiten oder nicht im PDF vorhandene Zitate abweisen. Diese Kontrolle MUST nicht als Beweis der inhaltlichen Richtigkeit ausgegeben werden.

#### Scenario: Erfundene Quelle oder falsche Kartenzahl
- **WHEN** das Modell ein nicht vorhandenes Zitat oder elf Karten liefert
- **THEN** wird der Lauf als ungültig ausgewiesen und keine freigegebene Ergebnisdatei erzeugt

### Requirement: Reproduzierbare lokale Demo
Der Ablauf SHALL ein eigenes deutschsprachiges Beispiel-PDF, Startanleitung, JSON-Ausgabe, maschinenlesbare Messdaten und eine manuelle Prüfliste bereitstellen. Modellname und Digest, Optionen, Ollama-Version, PDF-Hash, Seiten, tatsächliche Laufzeit und Quellenprüfergebnis SHALL erfasst werden. Verbindungsfehler und unvollständige Modellantworten SHALL als Fehler mit Diagnose erhalten bleiben. Ergebnisdateien für beliebige Nutzer-PDFs MUST außerhalb der versionierten Beispiele bleiben. Das Werkzeug MUST keine Spiele speichern oder produktive Dienste verändern.

#### Scenario: Erneuter Lauf mit gleichem PDF
- **WHEN** der dokumentierte lokale Befehl erneut ausgeführt wird
- **THEN** entstehen ein weiterer prüfbarer Vorschlag und dessen eigene Laufzeitmessung; identische Modelltexte werden nicht garantiert
