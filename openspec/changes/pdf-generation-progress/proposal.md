# Proposal

## Why
Die PDF-Fragenerstellung dauert mehrere Minuten und zeigt bisher nur einen Wartehinweis. Lehrkräfte sollen den tatsächlichen Verarbeitungsschritt und die Zahl bereits erzeugter Karten sehen.

## What Changes
- Authentifizierter Ereignisstrom für PDF-Auswertung, KI-Generierung, Kartenzähler und abschließende Quellenprüfung.
- Zugängliche Fortschrittsanzeige im bestehenden Editor, Laufzeit und Abbruchmöglichkeit; keine erfundenen Zeit- oder Gesamtprozentwerte.
- Bei Fehler, Verbindungsabbruch und erneutem Versuch bleiben vorhandene Editorinhalte erhalten. Ungeprüfte Teilergebnisse sind nicht übernehmbar.

## Capabilities
### New Capabilities
- `pdf-generation-progress`: Tatsächlicher Fortschritt der PDF-KI-Erstellung im Browser.
### Modified Capabilities
Keine.

## Impact
Quarkus-KI-Dienst und zusätzlicher Streaming-Endpunkt, Angular-API und Spielerstellung, Tests und Dokumentation. Bestehender synchroner Endpunkt bleibt kompatibel. Keine Datenbankmigration, dauerhaften Aufträge, automatischen Spielanlagen, Commits, Pushes oder Cloud-Rollouts.
