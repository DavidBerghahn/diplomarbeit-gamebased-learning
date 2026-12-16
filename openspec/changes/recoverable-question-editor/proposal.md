# Proposal

## Why
Nach der KI-Übernahme können Moduswechsel oder das Entfernen von Inhalten bisher Arbeit verlieren. Autoren brauchen sichtbare Bearbeitungsaktionen und Wiederherstellung ohne erneute Generierung.

## What Changes
- Fragen hinzufügen und einzeln entfernen, einschließlich der letzten Frage; entfernte Fragen im offenen Editor wiederherstellen.
- Einzelne Smart10-Karten leeren und wiederherstellen, auch nach manuellem Löschen eines KI-Textes; zwölf Kartenplätze bleiben erhalten.
- Entwürfe beim Wechsel zwischen Spieltypen und Smart10-Modi erhalten; derselbe Spieltyp löscht keine Inhalte.
- CSV ergänzt vorhandene Inhalte. KI-Originale bleiben von manueller Bearbeitung unabhängig verfügbar.

## Capabilities
### New Capabilities
- `recoverable-question-editor`: Verlustarme Bearbeitung und Wiederherstellung im offenen Spielerstellungseditor.
### Modified Capabilities
Keine.

## Impact
Angular-Spielerstellung, Tests und Dokumentation. Keine Backend-/Datenbankänderung oder neue Generierung zur Wiederherstellung. Wiederherstellung gilt bis zum Verlassen/Neuladen der Seite. Kein Commit, Push oder Rollout beauftragt.
