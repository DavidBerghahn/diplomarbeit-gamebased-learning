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

### Requirement: Meilenstein Goldglut
Das System SHALL den goldenen Namenseffekt mit Glühen und Funken nach 30 gespeicherten Partien freischalten, darunter mindestens zehn je Spieltyp.

#### Scenario: Mindestzahl pro Spieltyp fehlt
- **WHEN** eine Person 30 Partien abgeschlossen hat, aber bei einem Spieltyp unter zehn Partien liegt
- **THEN** bleibt Goldglut gesperrt und die Übersicht zeigt den Fortschritt für beide Spieltypen.

### Requirement: Fortgeschrittene Meilensteine
Das System SHALL Blitzserie nach acht richtigen Karten in Folge in einer abgeschlossenen Brain-12-Solopartie freischalten. Gedankenfunk SHALL nach drei gültigen Treffern als ratende Person in einer abgeschlossenen Clue-Jam-Partie verfügbar sein. Sternenkrone SHALL 60 gespeicherte Partien voraussetzen, davon 20 je Spieltyp.

#### Scenario: Namenseffekt anzeigen
- **WHEN** ein neuer Effekt ausgerüstet ist
- **THEN** zeigt die Startseite oder Lobby kurz eine Animation und die Klassenstatistik eine statische Darstellung. Bei reduzierter Bewegung bleibt der Effekt statisch.

### Requirement: Exklusiver Namenseffekt Galaxie
Das System SHALL Galaxie ausschließlich den drei aktiven Schulkonten des Projektteams mit Adminrolle anbieten. Die Freigabe gilt unabhängig vom Anzeigenamen und setzt keine abgeschlossenen Partien voraus.

#### Scenario: Projektkonto rüstet Galaxie aus
- **WHEN** ein berechtigtes Konto Galaxie ausrüstet
- **THEN** erscheint der Name in silberweißer Schrift mit violett-blauen Spiralbahnen. Die Animation läuft auf Startseite und Lobby einmalig. In der Klassenstatistik und bei reduzierter Bewegung bleibt der Effekt statisch.

#### Scenario: Anderes Konto fordert Galaxie an
- **WHEN** ein anderes Konto den Effekt direkt über die API anfordert
- **THEN** lehnt der Server die Anfrage ab.
