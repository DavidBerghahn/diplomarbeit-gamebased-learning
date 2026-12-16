## Purpose
Die Lernspiele und ihre Ansichten erhalten eine gemeinsame visuelle Sprache mit eigenen Spielnamen.

## ADDED Requirements
### Requirement: Einheitliche Spielnamen
Die Anwendung SHALL Brain 12 und Clue Jam als Anzeigenamen verwenden und bestehende gespeicherte Spiele und Links weiterhin unterstützen.

#### Scenario: Gespeichertes Spiel öffnen
- **WHEN** ein Spiel mit einer bisherigen Typkennung geöffnet wird
- **THEN** erscheint der neue Anzeigename und das Spiel ist wie zuvor nutzbar.

### Requirement: Design#1 und Teamfarben
Die Anwendung SHALL die wesentlichen Ansichten mit blauer Navigation, typografisch betonten Spielkacheln und vier HTL-Teamfarben gestalten.

#### Scenario: Multiplayer-Runde
- **WHEN** vier Teams im Spielraum angezeigt werden
- **THEN** erhalten sie Dunkelblau, Hellblau, Orange und Rot und der aktive Zug ist auch als Text erkennbar.
