## Why

Lehrkräfte sollen PDF-Inhalte erzeugen lassen und währenddessen andere Seiten der App benutzen können. Der bisherige Stream endet beim Verlassen des Editors.

## What Changes

- Ein gemeinsamer Reiter „KI-Generierung“ zeigt wartende, laufende, fertige und fehlgeschlagene Aufträge der angemeldeten Lehrkraft.
- Pro Lehrkraft sind bis zu fünf aktive PDF-Uploads zulässig. Bis zu fünf Blöcke je Dokument werden nacheinander erzeugt; eine Einreichung umfasst insgesamt höchstens 200 Dokumentseiten.
- Fertige Vorschläge lassen sich zur Prüfung im Spielstudio öffnen.

## Capabilities

### New Capabilities

- `background-pdf-ai-jobs`: PDF-Aufträge im Hintergrund mit Kontotrennung, Warteschlange und Rückkehr zum Entwurf.

## Impact

Angular-Navigation, Spielstudio und Quarkus-KI-API. Jeder Block verarbeitet einen PDF-Auszug. Das bestehende Dateigrößenlimit und die Zahl an Karten pro Block gelten weiter. Die PDF-Datei wird nicht abgelegt.
