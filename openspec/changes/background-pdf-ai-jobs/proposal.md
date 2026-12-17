## Why

Lehrkräfte sollen PDF-Inhalte erzeugen lassen und währenddessen andere Seiten der App benutzen können. Der bisherige Stream endet beim Verlassen des Editors.

## What Changes

- Ein gemeinsamer Reiter „KI-Aufträge“ zeigt wartende, laufende, fertige und fehlgeschlagene Aufträge der angemeldeten Lehrkraft.
- Pro Lehrkraft sind bis zu fünf aktive PDF-Aufträge zulässig. Die Modellaufrufe laufen der Reihe nach.
- Fertige Vorschläge lassen sich zur Prüfung im Spielstudio öffnen.

## Capabilities

### New Capabilities

- `background-pdf-ai-jobs`: PDF-Aufträge im Hintergrund mit Kontotrennung, Warteschlange und Rückkehr zum Entwurf.

## Impact

Angular-Navigation, Spielstudio und Quarkus-KI-API. Jeder Auftrag verarbeitet einen PDF-Auszug. Das bisherige Uploadlimit und die vorhandene Zahl an Karten pro Auftrag gelten weiter. Die PDF-Datei wird nicht abgelegt.
