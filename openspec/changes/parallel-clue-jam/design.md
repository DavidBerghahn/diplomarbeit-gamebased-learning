# Design

## Context

Ausgangscommit `5558aec`. Der Raumdienst hält aktuell einen einzelnen Clue-Jam-Zug. Die Lobby rendert diese eine Phase. Gespeicherte Versuche enthalten Team, Punktentscheidung und Korrekturstatus.

## Goals / Non-Goals

**Goals:** Teambezogene Aktionen synchronisieren, Informationen pro Verbindung filtern und die bestehende Ergebnisverbuchung für eine gemeinsame Runde nutzen.

**Non-Goals:** Neue Punkteformel, Änderung an den Spielregeln von Brain 12. Die gemeinsame WebSocket-Wiederverbindung steht in `smart10-session-persistence`.

## Decisions

- Der Server mischt den normalisierten, spielweiten Begriffspool einmal beim Start. Team und Runde erhalten je einen neuen Begriff. Die Partie beginnt direkt mit Hinweisen.
- WebSocket-Ansichten pro Empfänger erzeugen. Spieler sehen ihren Teamzustand und den gemeinsamen Abgabefortschritt. Hinweise vor dem Tipp stehen dem Ratenden erst nach vollständiger Abgabe zur Verfügung. Beim Urteil sieht der Host alle Hinweise des aktuellen Versuchs, auch ausgeblendete Duplikate. Derselbe Filter gilt für Broadcast und direkte Antworten.
- Host-Befehle binden das Urteil an Runde und Versuch. Stale oder doppelte Nachrichten bewerten dadurch nicht versehentlich das nächste Team. Abschluss und nachträgliche Punktkorrektur nutzen bestehende Versuchs- und Ergebnisdatensätze.
- Jede Begriffskarte bestimmt eine Runde und stellt mindestens einen Begriff bereit. Kategorien sind optional. Bestehende Karten sowie KI-Ausgaben mit sechs Begriffen tragen alle ihre Begriffe zum Pool bei. CSV-Importe lassen unterschiedlich große Karten zu.

## Risks / Trade-offs

- Verlässt ein Gast den Raum oder verstreicht seine 60-Sekunden-Wiederverbindungsfrist, passen sich die beteiligten Teams an. Teams mit weniger als zwei Mitgliedern spielen keine neuen Versuche. Fällt der Ratende nach Freigabe des Zielbegriffs aus, überspringt der Server dessen offenen Versuch. Abgegebene Tipps bleiben bewertbar. Der endgültige Verlust des Hosts bricht die Partie ab. Ein temporär getrennter Teilnehmer kann seine Teamrolle und den bisherigen Zustand mit frischem Ticket wiedererlangen. Automatische Tipps sind nicht vorgesehen.
- Die ältere Fünf-Begriffe-Regel in `smart10-session-persistence` beim Umsetzen mit diesem Change abgleichen.

## Migration Plan

Frontend und Backend gemeinsam veröffentlichen. Gespeicherte Karten und bisherige Ergebnisse bleiben lesbar. Ein Rückwechsel auf feste Kartengrößen erfordert die Prüfung neu gespeicherter Inhalte.
