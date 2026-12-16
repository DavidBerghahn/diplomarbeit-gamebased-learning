## Purpose

Lehrkräfte und Lernende können sich einen rein optischen Namenseffekt durch aktive Spielteilnahme verdienen.

## ADDED Requirements

### Requirement: Meilenstein Am Ball
Das System SHALL gespeicherte, abgeschlossene Teilnahmen an Brain 12 und Clue Jam zählen und nach fünf Partien den goldenen Namenseffekt freischalten.

#### Scenario: Gespeicherte Teilnahme
- **WHEN** eine Person eine gespeicherte Solo- oder Multiplayer-Partie als Teilnehmer abschließt
- **THEN** zählt diese Partie einmal für den eigenen Fortschritt.

#### Scenario: Gesperrter Effekt
- **WHEN** eine Person vor der fünften gezählten Partie den Effekt aktivieren möchte
- **THEN** verweigert der Server die Aktivierung.

### Requirement: Sichtbarer Namenseffekt
Das System SHALL den auswählbaren Namenseffekt im Profil anzeigen und die Auswahl pro Konto speichern.

#### Scenario: Aktiven Namenseffekt anzeigen
- **WHEN** eine Person den freigeschalteten Effekt ausrüstet
- **THEN** erscheint der Anzeigename auf der Startseite, in der Lobby und in der Klassenstatistik mit dem gewählten Effekt.

#### Scenario: Effekt ablegen
- **WHEN** eine Person den aktiven Effekt ablegt
- **THEN** erscheint der Anzeigename wieder standardmäßig.

### Requirement: Weitere Namenseffekte
Das System SHALL fünf weitere Meilensteine mit eigenem Namenseffekt anzeigen. Die Bedingungen sind eine Partie insgesamt, drei Brain-12-Partien, drei Clue-Jam-Partien, je eine Partie in beiden Spieltypen und 15 Partien insgesamt.

#### Scenario: Effekt wechseln
- **WHEN** eine Person einen anderen freigeschalteten Effekt ausrüstet
- **THEN** ersetzt dieser den zuvor verwendeten Effekt.
