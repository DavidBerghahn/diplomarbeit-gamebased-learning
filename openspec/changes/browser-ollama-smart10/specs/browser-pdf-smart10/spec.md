# Spec Delta
## Purpose
Eigene PDF-Auszüge werden in der browserbasierten Spielerstellung in prüfbare Smart10-Vorschläge umgewandelt und erst nach Bestätigung übernommen.
## ADDED Requirements
### Requirement: Berechtigte lokale Generierung
Nur aktive Lehrkräfte/Admins SHALL den konfigurierten Ollama-Dienst über das Backend zur Generierung nutzen. PDF-, Seiten- und Kontextgrenzen SHALL serverseitig gelten. Ungültige Quellen, Kartenzahlen und Lösungen MUST abgewiesen werden. Uploads MUST nicht dauerhaft gespeichert werden.
#### Scenario: Fehlende Rechte
- **WHEN** ein Schüler oder inaktiver Benutzer die Generierung aufruft
- **THEN** wird der Aufruf vor einer PDF-/Modellverarbeitung abgewiesen
#### Scenario: Ungültiger Vorschlag
- **WHEN** eine Modellantwort nicht zwölf unterschiedliche Karten mit Boolean-Lösungen und passenden PDF-Zitaten enthält
- **THEN** wird kein Vorschlag übernommen und eine konkrete Fehlermeldung angezeigt
### Requirement: Browserprüfung und Übernahme
Die Smart10-Wahr/Falsch-Spielerstellung SHALL PDF-Upload, physische Seitenauswahl und eine Vorschau mit Quellen und Lösungen anbieten. Übernahme SHALL eine ausdrückliche Prüfbestätigung erfordern und vorhandene Editorinhalte erhalten. Speichern SHALL weiterhin allein der bestehende explizite Speichervorgang durchführen.
#### Scenario: Vorschlag bestätigen
- **WHEN** der Autor die Vorschau bestätigt und übernimmt
- **THEN** wird eine editierbare Frage mit zwölf Karten hinzugefügt; es wird noch kein Spiel gespeichert
#### Scenario: Fehler oder fehlende Bestätigung
- **WHEN** die Generierung scheitert oder der Vorschlag nicht bestätigt wurde
- **THEN** bleiben vorhandene Inhalte unverändert und die Übernahme ist gesperrt
