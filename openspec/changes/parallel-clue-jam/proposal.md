# Proposal

## Why

Bei Clue Jam wartet jedes Team aktuell auf den vollständigen Zug des vorherigen Teams. Gemeinsame Runden verkürzen diese Wartezeit und lassen die Entscheidung beim Host.

## What Changes

- Pro Runde erhält jedes Team automatisch einen anderen Zufallsbegriff aus dem gemeinsamen Pool der gesamten Partie.
- Nach der Kartenauswahl sammeln alle Teams parallel Hinweise und geben je einen Tipp ab. Fertige Teams warten auf die übrigen Teams.
- Erst nach allen Tipps sieht der Host die Versuche einzeln in Teamreihenfolge. Pro Versuch sieht er Zielbegriff, Hinweise und Tipp zusammen und entscheidet einmal zwischen gültig und ungültig. Ein ungültiger Versuch bringt keinen Punkt.
- Begriffskarten und CSV-Importe erlauben variable Begriffsanzahlen und optionale Kategorien. Bestehende Spiele verwenden ihre vorhandenen Begriffe als Pool.

## Capabilities

### New Capabilities

- `clue-jam-parallel-rounds`: Gemeinsamer Begriffspool, getrennte Teamzüge und anschließende Host-Bewertung.

### Modified Capabilities

## Impact

Angular-Lobby, Editor und CSV, Quarkus-Raumdienst, personalisierte WebSocket-Nachrichten sowie Backend- und Frontendtests. Die frühere Fünf-Begriffe-Regel im offenen Change `smart10-session-persistence` wird für Clue Jam durch diese Anforderung präzisiert. Technische Kennung und gespeicherte Ergebnisse bleiben kompatibel.
