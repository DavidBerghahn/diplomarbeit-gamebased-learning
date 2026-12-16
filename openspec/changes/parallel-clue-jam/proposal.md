# Proposal

## Why

Bei Clue Jam wartet jedes Team aktuell auf den vollständigen Zug des vorherigen Teams. Gemeinsame Runden verkürzen diese Wartezeit und lassen die Entscheidung beim Host.

## What Changes

- Pro Runde stehen sechs verdeckte Begriffe zur Auswahl. Die Ratenden wählen in Teamreihenfolge aus dem gemeinsamen Pot. Jede Karte ist pro Runde nur einmal verfügbar.
- Nach der Kartenauswahl sammeln alle Teams parallel Hinweise und geben je einen Tipp ab. Fertige Teams warten auf die übrigen Teams.
- Erst nach allen Tipps sieht der Host die Versuche einzeln in Teamreihenfolge. Pro Versuch sieht er Zielbegriff, Hinweise und Tipp zusammen und entscheidet einmal zwischen gültig und ungültig. Ein ungültiger Versuch bringt keinen Punkt.
- **BREAKING** für das Inhaltsformat: Neue oder bearbeitete Karten und CSV-Importe benötigen sechs Begriffe. Bestehende Karten mit fünf Begriffen bleiben für bis zu fünf Teams spielbar und lassen sich im Editor ergänzen.

## Capabilities

### New Capabilities

- `clue-jam-parallel-rounds`: Gemeinsamer Pot, getrennte Teamzüge und anschließende Host-Bewertung.

### Modified Capabilities

## Impact

Angular-Lobby, Editor und CSV, Quarkus-Raumdienst, personalisierte WebSocket-Nachrichten sowie Backend- und Frontendtests. Die frühere Fünf-Begriffe-Regel im offenen Change `smart10-session-persistence` wird für Clue Jam durch diese Anforderung präzisiert. Technische Kennung und gespeicherte Ergebnisse bleiben kompatibel.
