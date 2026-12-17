## Why

Das bisherige Spielstudio zeigt die Einstellungen, Importe und alle Fragen gleichzeitig. Besonders nach einem CSV-Import ist schwer erkennbar, welche Fragen bereits vollständig sind.

## What Changes

- Spiel einrichten, Inhalte bearbeiten und die Zusammenfassung prüfen.
- In der Fragenliste den Bearbeitungsstand anzeigen und jeweils einen Eintrag bearbeiten.
- Erlaubte Spielkopien vor dem Speichern im Studio bearbeiten und die PDF-KI in der Inhaltsphase direkt anzeigen.
- Im letzten Schritt die Sichtbarkeit festlegen und bei fehlenden Angaben gezielt zur betroffenen Stelle springen.

## Capabilities

### New Capabilities

- `spielstudio-workflow` für die schrittweise Erstellung und Bearbeitung im Spielstudio.

### Modified Capabilities

## Impact

Angular-Spielstudio, Kopier-Endpunkt und ihre Tests. Die PDF-Generierung verwendet ihre bestehenden Schnittstellen.
