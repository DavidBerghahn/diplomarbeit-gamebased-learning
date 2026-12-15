# Proposal

## Why
Der Nutzer stellt klar, dass eigene PDFs im Browser statt nur per Skript verarbeitet werden sollen. Die bestehende Spielerstellung benötigt eine Vorschau mit prüfbaren KI-Karten und expliziter Übernahme.

## What Changes
- Authentifizierter PDF-/Ollama-Endpunkt für aktive Lehrkräfte und Admins, ohne automatische Spielanlage.
- PDF-Upload, physische Seitenauswahl, Quellen-/Lösungsvorschau, Prüfbestätigung und Übernahme im Smart10-Wahr/Falsch-Editor.
- Konfigurierbarer Ollama-Dienst, Größen-/Kontextgrenzen, transparente Fehler und Tests.

## Capabilities
### New Capabilities
- `browser-pdf-smart10`: Browserbasierte Generierung und Übernahme mit Quellenprüfung.
### Modified Capabilities
Keine.

## Impact
Quarkus/PDFBox, Angular-Spielerstellung und Dokumentation. Keine Migration, Fortschrittsanzeige, Automationen oder Cloud-Änderungen. Lokaler Skriptprototyp bleibt erhalten. Kein Commit/Push ohne eigenen Auftrag. Umsetzung entsprechend bestehender Nutzerfreigabe in diesem Chat.
