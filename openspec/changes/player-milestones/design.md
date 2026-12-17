## Context

Die vorhandene Ergebnisspeicherung erfasst abgeschlossene Partien und deren Teilnehmende.

## Goals / Non-Goals

Zehn erspielbare Badges und ein exklusiver Projekteffekt mit eigenem Fortschritt und jeweils einem kontogebundenen Namenseffekt. Spielregeln und Punkte bleiben unabhängig davon.

## Decisions

Der Backend-Endpunkt zählt gespeicherte Teilnahmen an Brain 12 und Clue Jam. Der aktive Effekt wird am Benutzerkonto gespeichert. Beim Betreten einer Lobby liest der Server den Effekt aus dem Konto und gibt ausschließlich den Effektcode mit dem Spielernamen aus. Startseite, Profilansicht, Lobby und Klassenstatistik nutzen dieselbe Gestaltung des Namens. Die Klassenstatistik gibt den Effekt zusammen mit den bereits sichtbaren Schülerdaten zurück.

## Risks / Trade-offs

Partien ohne Ergebnis und bloßes Hosten ergeben keinen Fortschritt. Die Migration erweitert die erlaubten Effektwerte und übernimmt bestehende Einstellungen. Gespeicherte Solo-Antworten werden nach ihrer Reihenfolge ausgewertet. Für ältere Antworten dient der Zeitstempel als Grundlage. Gleichzeitige richtige und falsche Antworten unterbrechen dabei die Serie vorsichtshalber. Clue Jam speichert für neue Versuche die Kennung der ratenden Person. Korrigierte Versuche zählen nicht. Die drei neuen Effekte sind auf Startseite und Lobby einmalig animiert und in der Klassenstatistik statisch.
